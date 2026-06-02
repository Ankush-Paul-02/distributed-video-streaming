package com.paul.contentservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MovieResponse {
    private String id;
    private String title;
    private String description;
    private String genre;
    private String director;
    private String cast;
    private Integer releaseYear;
    private Double rating;
    private String thumbnailUrl;
    private Double durationInMinutes;
    private String videoKey;
    private String hlsUrl;
    private String videoStatus;
    private Instant createdAt;
}
