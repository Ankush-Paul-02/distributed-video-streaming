package com.paul.encodingservice.service;

import com.paul.encodingservice.event.VideoUploadedEvent;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class VideoEventConsumer {

    private final EncodingService encodingService;

    /**
     * listens to (video.uploaded) topic
     * triggered when a raw video is upload to s3
     * <p>
     * flow:
     * video-service -> s3 -> kafka (video.uploaded)
     * -> this consumer
     * -> encodingService.encodeVideo()
     * -> FFmpeg
     * -> s3 (encoded video)
     * -> kafka (video.encoded)
     */
    @KafkaListener(topics = "video.uploaded", groupId = "encoding-service-group")
    public void consumeVideoUploadedEvent(@NonNull VideoUploadedEvent event) {
        log.info("Consumed video uploaded event for movie: {}", event.getMovieId());

        try {
            encodingService.encodeVideo(event);
        } catch (Exception e) {
            log.error("Error processing video uploaded event for movie {}: {}", event.getMovieId(), e.getMessage());
        }
    }
}
