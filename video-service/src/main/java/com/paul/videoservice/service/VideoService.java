package com.paul.videoservice.service;

import com.paul.videoservice.event.VideoUploadedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class VideoService {

    private final S3Client s3Client;
    private final KafkaTemplate<String, VideoUploadedEvent> kafkaTemplate;

    @Value("${aws.s3.bucket}")
    private String bucketName;

    private final static String VIDEO_UPLOADED_TOPIC = "video.uploaded";

    public String uploadVideo(String movieId, MultipartFile file) throws IOException {
        log.info("Uploading video for movie: {} file size: {}", movieId, file.getSize() / (1024 * 1024));

        String videoKey = "raw/" + movieId + "/" + UUID.randomUUID() + "_" + file.getOriginalFilename();

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(videoKey)
                .contentType(file.getContentType())
                .contentLength(file.getSize())
                .build();

        s3Client.putObject(
                putObjectRequest,
                RequestBody.fromInputStream(file.getInputStream(), file.getSize())
        );

        log.info("video uploaded to s3");

        VideoUploadedEvent videoUploadedEvent = VideoUploadedEvent.builder()
                .movieId(movieId)
                .videoKey(videoKey)
                .bucketName(bucketName)
                .originalFilename(file.getOriginalFilename())
                .fileSizeBytes(file.getSize())
                .build();

        kafkaTemplate.send(VIDEO_UPLOADED_TOPIC, movieId, videoUploadedEvent);
        log.info("video uploaded event sent to kafka");
        return videoKey;
    }
}
