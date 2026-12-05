package today.wishwordrobe.clothes.messaging;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import today.wishwordrobe.clothes.application.ClothesService;
import today.wishwordrobe.clothes.domain.ClothesResponse;
import today.wishwordrobe.clothes.messaging.dto.ClothesMatchedEvent;
import today.wishwordrobe.clothes.messaging.dto.WeatherEvent;

/*
spring AMQP



*/


@Slf4j
@Component
@RequiredArgsConstructor
public class WeatherEventConsumer {
  private final ClothesService clothesService;
  private final ClothesMatchedEventPublisher clothesMatchedEventPublisher;

  // 샘플 계정 userId (비어 있으면 폴백 비활성)
  @Value("${sample.user-id:}")
  private String sampleUserId;

  @RabbitListener(queues =RabbitMQConfig.WEATHER_QUEUE)
  public void handleWeatherEvent(WeatherEvent event){
    //weather.clothes.queue에서 메시지 수신 시 자동 호출
    //Sprint이 Json -> weatherEvent 객체로 역직렬화
    log.info("WeatherEvent 수신. userId={}, maxTemp={}, minTemp={}",
                event.getUserId(), event.getMaxTemperature(), event.getMinTemperature());

    //기온 정보가 없으면 발행하지 않고 종료
    //예외 던지면 Spring AMQP 기본 설정상 메시지가 큐로 재적재되어 무한 재시도하게됨
    List<ClothesResponse> recommended = clothesService.recommendByTemperatures(event.getUserId(),
     event.getMaxTemperature(), 
     event.getMinTemperature(), 
     null);

    // 등록된 옷이 없으면 샘플 계정의 옷(기온 구간별로 미리 등록해 둔 것)으로 대체
    if (recommended.isEmpty() && sampleUserId != null && !sampleUserId.isBlank()) {
      log.info("userId={} 옷 없음 -> 샘플 계정 {} 으로 추천", event.getUserId(), sampleUserId);
      recommended = clothesService.recommendByTemperatures(Long.valueOf(sampleUserId.trim()),
          event.getMaxTemperature(), event.getMinTemperature(), null);
    }
    List<ClothesItemDto> recommendedClothes = new ArrayList<>();
    for(ClothesResponse r : recommended){
      recommendedClothes.add(toDto(r));
    }

   
    ClothesMatchedEvent matchedEvent= new ClothesMatchedEvent(
      UUID.randomUUID().toString(),
      event.getUserId(),
      event.getFcmToken(),
      event.getMaxTemperature(),
      event.getMinTemperature(),
      event.getSkyCondition(),
      event.getPrecipitationType(),
      recommendedClothes
      
    );
    clothesMatchedEventPublisher.publish(matchedEvent);

  }

   private ClothesItemDto toDto(ClothesResponse r){
    String imageUrl = r.getImageUrl();
     if (imageUrl != null && imageUrl.startsWith("data:")) {
      imageUrl = null;
    }
    
    
    return new ClothesItemDto(
        r.getClothesId(),
        r.getName(),
        r.getCategory().name(),
        imageUrl
      );
    }



 

}
