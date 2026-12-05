package today.wishwordrobe.clothes.messaging;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import today.wishwordrobe.clothes.application.ClothesService;
import today.wishwordrobe.clothes.domain.ClothesResponse;
import today.wishwordrobe.clothes.domain.ClothingCategory;
import today.wishwordrobe.clothes.messaging.dto.ClothesMatchedEvent;
import today.wishwordrobe.clothes.messaging.dto.WeatherEvent;

@ExtendWith(MockitoExtension.class)
public class WeatherEventConsumerTest {
    @Mock
    private ClothesService clothesService;

    @Mock
    private ClothesMatchedEventPublisher clothesMatchedEventPublisher;

    @InjectMocks
    private WeatherEventConsumer weatherEventConsumer;

    @Test
    void 정상_이벤트_수신시_추천결과_발행() {
        // given
        WeatherEvent event = new WeatherEvent();
        event.setUserId(1L);
        event.setMaxTemperature(25.0);
        event.setMinTemperature(15.0);
        event.setSkyCondition("맑음");
        event.setFcmToken("test-fcm-token");

        ClothesResponse response = new ClothesResponse(
                1L, "흰 티셔츠", ClothingCategory.TOP, "http://test.com/image.png");

        when(clothesService.recommendByTemperatures(1L, 25.0, 15.0, null))
                .thenReturn(List.of(response));

        // when
        weatherEventConsumer.handleWeatherEvent(event);

        // then
        verify(clothesMatchedEventPublisher, times(1))
                .publish(any(ClothesMatchedEvent.class));
    }

    @Test
    void 최고기온만_있을때_최저기온_null로_전달() {
        // given
        WeatherEvent event = new WeatherEvent();
        event.setUserId(1L);
        event.setMaxTemperature(25.0);
        event.setMinTemperature(null);
        event.setFcmToken("test-fcm-token");

        when(clothesService.recommendByTemperatures(eq(1L), eq(25.0), isNull(), isNull()))
                .thenReturn(List.of());

        // when
        weatherEventConsumer.handleWeatherEvent(event);

        // then
        verify(clothesMatchedEventPublisher, times(1))
                .publish(any(ClothesMatchedEvent.class));
    }

    @Test
    void 기온_둘다_null이면_예외발생하고_발행되지않음() {
        // given
        WeatherEvent event = new WeatherEvent();
        event.setUserId(1L);
        event.setMaxTemperature(null);
        event.setMinTemperature(null);
        event.setFcmToken("test-fcm-token");

        when(clothesService.recommendByTemperatures(eq(1L), isNull(), isNull(), isNull()))
                .thenThrow(new IllegalStateException("Temperature data is missing"));

        // when & then
        assertThrows(IllegalStateException.class,
                () -> weatherEventConsumer.handleWeatherEvent(event));

        verify(clothesMatchedEventPublisher, never()).publish(any(ClothesMatchedEvent.class));
    }

    @Test
    void 옷이_없으면_샘플계정_옷으로_추천() {
        // given: 샘플 계정 102번 설정
        ReflectionTestUtils.setField(weatherEventConsumer, "sampleUserId", "102");

        WeatherEvent event = new WeatherEvent();
        event.setUserId(1L);
        event.setMaxTemperature(25.0);
        event.setMinTemperature(15.0);
        event.setFcmToken("test-fcm-token");

        ClothesResponse sample = new ClothesResponse(
                10L, "샘플 셔츠", ClothingCategory.TOP, "http://test.com/sample.png");

        when(clothesService.recommendByTemperatures(1L, 25.0, 15.0, null))
                .thenReturn(List.of());
        when(clothesService.recommendByTemperatures(102L, 25.0, 15.0, null))
                .thenReturn(List.of(sample));

        // when
        weatherEventConsumer.handleWeatherEvent(event);

        // then: 알림 대상은 원래 유저, 옷은 샘플 계정 것
        ArgumentCaptor<ClothesMatchedEvent> captor = ArgumentCaptor.forClass(ClothesMatchedEvent.class);
        verify(clothesMatchedEventPublisher).publish(captor.capture());
        ClothesMatchedEvent published = captor.getValue();

        assertEquals(1L, published.getUserId());
        assertEquals(1, published.getRecommendedClothes().size());
        assertEquals("샘플 셔츠", published.getRecommendedClothes().get(0).getName());
        assertEquals("http://test.com/sample.png", published.getRecommendedClothes().get(0).getImageUrl());
    }

    @Test
    void 옷이_있으면_샘플계정_조회하지_않음() {
        // given
        ReflectionTestUtils.setField(weatherEventConsumer, "sampleUserId", "102");

        WeatherEvent event = new WeatherEvent();
        event.setUserId(1L);
        event.setMaxTemperature(25.0);
        event.setMinTemperature(15.0);

        ClothesResponse mine = new ClothesResponse(
                1L, "내 티셔츠", ClothingCategory.TOP, "http://test.com/mine.png");

        when(clothesService.recommendByTemperatures(1L, 25.0, 15.0, null))
                .thenReturn(List.of(mine));

        // when
        weatherEventConsumer.handleWeatherEvent(event);

        // then
        verify(clothesService, never()).recommendByTemperatures(eq(102L), any(), any(), any());
        ArgumentCaptor<ClothesMatchedEvent> captor = ArgumentCaptor.forClass(ClothesMatchedEvent.class);
        verify(clothesMatchedEventPublisher).publish(captor.capture());
        assertEquals("내 티셔츠", captor.getValue().getRecommendedClothes().get(0).getName());
    }
}
