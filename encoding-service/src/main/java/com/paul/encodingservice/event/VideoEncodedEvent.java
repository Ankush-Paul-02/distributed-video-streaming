package com.paul.encodingservice.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoEncodedEvent {

    private String movieId;
    private String hlsUrl; // master playlist url for streaming
    private String masterPlaylistKey; // s3 key if master.m3u8
    private boolean success;
    private String errorMessage;
}
