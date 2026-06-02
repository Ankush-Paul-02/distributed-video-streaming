package com.paul.encodingservice.service;

import com.paul.encodingservice.event.VideoEncodedEvent;
import com.paul.encodingservice.event.VideoUploadedEvent;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class EncodingService {

    private final S3Client s3Client;
    private final KafkaTemplate<String, VideoEncodedEvent> kafkaTemplate;

    @Value("${aws.s3.bucket}")
    private String bucketName;

    @Value("${ffmpeg.path}")
    private String ffmpegPath;

    @Value("${encoding.base-path}")
    private String basePath;

    private static final String VIDEO_ENCODED_TOPIC = "video.encoded";

    // video qualities to encode
    // format: resolution, bitrate, height
    private final List<int[]> VIDEO_QUALITIES = List.of(
            new int[]{1920, 5000, 5000}, // 1080p - 5000k bitrate
            new int[]{1280, 2800, 720},  // 720p - 2800k bitrate
            new int[]{854, 1200, 480},    // 480p - 1200k bitrate
            new int[]{640, 800, 360}   // 360p - 800k bitrate
    );

    /**
     * Steps:
     * 1. Down raw file from s3
     * 2. Encode to multiple qualities using FFmpeg
     * 3. Generate hls playlist (.m3u8) for each quality
     * 4. create master playlist
     * 5. upload all encoded files back to s3
     * 6. publish video encoded event to kafka
     *
     * @param event event
     */
    public void encodeVideo(@NonNull VideoUploadedEvent event) {
        log.info("Start encoding video event for movie: {}", event.getMovieId());

        // create a unique path for movie
        String jobPath = basePath + "/" + event.getMovieId();

        try {
            // create temp directory
            Files.createDirectories(Paths.get(jobPath));
            Files.createDirectories(Paths.get(jobPath + "/encoded"));

            // download raw video from s3
            String localVideoPath = jobPath + "/raw_video.mp4";
            downloadFromS3(event.getVideoKey(), localVideoPath);
            log.info("Raw video downloaded successfully to {}", localVideoPath);

            // encode to multiple qualities and generate playlists
            for (int[] quality : VIDEO_QUALITIES) {
                int width = quality[0];
                int bitrate = quality[1];
                int height = quality[2];

                String qualityDir = jobPath + "/encoded/" + height + "p";
                Files.createDirectories(Paths.get(qualityDir));
                encodeToHls(localVideoPath, qualityDir, width, height, bitrate);
                log.info("Video encoded successfully for quality {}p", height);
            }

            // generate master playlist
            String masterPlaylistPath = jobPath + "/encoded/master.m3u8";
            generateMasterPlaylist(masterPlaylistPath);
            log.info("Master playlist downloaded successfully to {}", masterPlaylistPath);


            // upload all resources to s3
            String encodedPrefix = "encoded/" + event.getMovieId() + "/";
            uploadEncodedFileToS3(jobPath + "/encoded", encodedPrefix);
            log.info("All files uploaded successfully to {}", encodedPrefix);

            // publish video encoded event to kafka
            String masterPlaylistKey = encodedPrefix + "master.m3u8";
            String hlsUrl = "https://" + bucketName + ".s3.amazonaws.com/" + masterPlaylistKey;

            VideoEncodedEvent encodedSuccessEvent = VideoEncodedEvent.builder()
                    .movieId(event.getMovieId())
                    .hlsUrl(hlsUrl)
                    .masterPlaylistKey(masterPlaylistKey)
                    .success(true)
                    .errorMessage(null)
                    .build();

            kafkaTemplate.send(VIDEO_ENCODED_TOPIC, event.getMovieId(), encodedSuccessEvent);
            log.info("Video encoded event publish for movie: {}", event.getMovieId());
        } catch (Exception e) {
            log.error("Error encoding video for movie: {}", event.getMovieId(), e);
            VideoEncodedEvent encodedFailureEvent = VideoEncodedEvent.builder()
                    .movieId(event.getMovieId())
                    .hlsUrl(null)
                    .masterPlaylistKey(null)
                    .success(false)
                    .errorMessage(e.getMessage())
                    .build();
            kafkaTemplate.send(VIDEO_ENCODED_TOPIC, event.getMovieId(), encodedFailureEvent);
        } finally {
            cleanupTempFiles(jobPath);
        }
    }

    private void cleanupTempFiles(String jobPath) {
        Path dirPath = Paths.get(jobPath);

        if (!Files.exists(dirPath)) {
            return;
        }

        try (Stream<Path> paths = Files.walk(dirPath)) {
            paths.sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.delete(path);
                        } catch (IOException e) {
                            log.error("Failed to delete {}", path, e);
                        }
                    });

            log.info("Cleaned up temp files successfully");
        } catch (IOException e) {
            log.error("Error cleaning up temporary files for job path: {}", jobPath, e);
        }
    }

    private void uploadEncodedFileToS3(String localDir, String s3Prefix) {
        File directory = new File(localDir);
        uploadDirectoryToS3(directory, localDir, s3Prefix);
    }

    private void uploadDirectoryToS3(@NonNull File directory, String baseDir, String s3Prefix) {
        File[] files = directory.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isDirectory()) {
                    uploadDirectoryToS3(file, baseDir, s3Prefix);
                } else {
                    String relativePath = file.getAbsolutePath()
                            .substring(baseDir.length() + 1)
                            .replace("\\", "/");

                    String s3Key = s3Prefix.endsWith("/")
                            ? s3Prefix + relativePath
                            : s3Prefix + "/" + relativePath;

                    String contentType;

                    if (file.getName().endsWith(".m3u8")) {
                        contentType = "application/vnd.apple.mpegurl";
                    } else if (file.getName().endsWith(".ts")) {
                        contentType = "video/mp2t";
                    } else {
                        contentType = "application/octet-stream";
                    }

                    PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                            .bucket(bucketName)
                            .key(s3Key)
                            .contentType(contentType)
                            .build();
                    s3Client.putObject(putObjectRequest, RequestBody.fromFile(file));
                    log.info("Uploaded {} to S3", s3Key);
                }
            }
        }
    }

    private void generateMasterPlaylist(String masterPlaylistPath) {
        StringBuilder master = new StringBuilder();
        master.append("#EXTM3U\n");
        master.append("#EXT-X-VERSION:3\n");

        // add each quality to master playlist

        int[][] qualities = {
                {1920, 5000, 5000}, // 1080p - 5000k bitrate
                {1280, 2800, 720},  // 720p - 2800k bitrate
                {854, 1200, 480},    // 480p - 1200k bitrate
                {640, 800, 360}   // 360p - 800k bitrate
        };

        for (int[] quality : qualities) {
            int width = quality[0];
            int bitrate = quality[1];
            int height = quality[2];

            master.append("#EXT-X-STREAM-INF:BANDWIDTH=")
                    .append(bitrate * 1000)
                    .append(",RESOLUTION=")
                    .append(width)
                    .append("x")
                    .append(height)
                    .append(",CODECS=\"avc1.42e01e,mp4a.40.2\"\n")
                    .append(height)
                    .append("p/playlist.m3u8\n");
        }

        try {
            Files.writeString(Paths.get(masterPlaylistPath), master.toString());
        } catch (Exception e) {
            log.error("Error writing master playlist to file: {}", e.getMessage());
        }
    }

    private void encodeToHls(String inputPath, String outputDir, int width, int height, int bitrate) {
        String playlistPath = outputDir + "/playlist.m3u8";
        String segmentPattern = outputDir + "/segment_%03d.ts";

        // FFmpeg command for hls encoding
        List<String> command = Arrays.asList(
                ffmpegPath,
                // Input video file
                "-i", inputPath,
                // Resize video to target resolution (e.g., 1280x720)
                "-vf", "scale=" + width + ":" + height,
                // Use H.264 video codec for maximum compatibility
                "-c:v", "libx264",
                // Set target video bitrate (e.g., 2500k)
                "-b:v", bitrate + "k",
                // Use AAC audio codec
                "-c:a", "aac",
                // Set audio bitrate
                "-b:a", "128k",
                // Duration of each HLS segment in seconds
                "-hls_time", "10",
                // Keep all segments in the playlist
                "-hls_list_size", "0",
                // Naming pattern for generated .ts segment files
                "-hls_segment_filename", segmentPattern,
                // Output format is HLS
                "-f", "hls",
                // Output playlist file (.m3u8)
                playlistPath
        );


        try {
            ProcessBuilder processBuilder = new ProcessBuilder(command);
            processBuilder.redirectErrorStream(true);
            Process process = processBuilder.start();
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                log.error("Error while encoding video playlist to HLS: {}", exitCode);
                throw new RuntimeException("FFmpeg encoding failed with exit code: " + exitCode);
            }
            log.info("Successfully encoded video playlist to HLS");
        } catch (Exception e) {
            log.error("Error encoding FFmpeg encoding to HLS: {}", e.getMessage());
        }
    }

    private void downloadFromS3(String videoKey, String localVideoPath) {
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(videoKey)
                .build();
        s3Client.getObject(getObjectRequest, Paths.get(localVideoPath));
        log.info("Downloaded {} from S3", videoKey);
    }
}
