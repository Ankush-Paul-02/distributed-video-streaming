package com.paul.contentservice.service;

import com.paul.contentservice.data.enums.Genre;
import com.paul.contentservice.data.enums.VideoStatus;
import com.paul.contentservice.data.models.Movie;
import com.paul.contentservice.dto.MovieRequest;
import com.paul.contentservice.dto.MovieResponse;
import com.paul.contentservice.repository.MovieRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class MovieService {

    private final MovieRepository movieRepository;

    public MovieResponse createMovie(MovieRequest movieRequest) {
        log.info("Creating movie with title: {}", movieRequest.getTitle());

        Movie movie = Movie.builder()
                .title(movieRequest.getTitle())
                .description(movieRequest.getDescription())
                .genre(movieRequest.getGenre() != null ? Genre.valueOf(movieRequest.getGenre()) : null)
                .director(movieRequest.getDirector() != null ? movieRequest.getDirector() : null)
                .cast(movieRequest.getCast() != null ? movieRequest.getCast() : null)
                .releaseYear(movieRequest.getReleaseYear() != 0 ? movieRequest.getReleaseYear() : null)
                .rating(movieRequest.getRating() != null ? movieRequest.getRating() : null)
                .thumbnailUrl(movieRequest.getThumbnailUrl() != null ? movieRequest.getThumbnailUrl() : null)
                .durationInMinutes(movieRequest.getDurationInMinutes() != null ? movieRequest.getDurationInMinutes() : null)
                .videoStatus(VideoStatus.PENDING)
                .build();

        movie = movieRepository.save(movie);
        log.info("Movie with id: {} is saved.", movie.getId());
        return mapToMovieResponse(movie);
    }

    public List<MovieResponse> findAllMovies() {
        return movieRepository.findAll().stream().map(this::mapToMovieResponse).toList();
    }

    public MovieResponse findMovieById(String id) {
        Optional<Movie> optionalMovie = movieRepository.findById(id);
        if (optionalMovie.isEmpty()) {
            log.warn("Movie with id {} not found", id);
            throw new RuntimeException("Movie with id " + id + " not found");
        }
        return mapToMovieResponse(optionalMovie.get());
    }

    public List<MovieResponse> findMoviesByGenre(String genre) {
        log.info("Finding movies by genre: {}", genre);
        return movieRepository.findByGenre(Genre.valueOf(genre))
                .stream()
                .map(this::mapToMovieResponse)
                .toList();
    }

    public List<MovieResponse> searchMovies(String title) {
        log.info("Searching for movies with title: {}", title);
        return movieRepository.findByTitleContainingIgnoreCase(title)
                .stream()
                .map(this::mapToMovieResponse)
                .toList();
    }

    @Transactional
    public void updateMovieVideo(String id, String videoKey, String hlsUrl) {
        log.info("Updating movie with id: {}", id);

        Optional<Movie> optionalMovie = movieRepository.findById(id);
        if (optionalMovie.isEmpty()) {
            log.warn("Movie with id {} not found", id);
            throw new RuntimeException("Movie with id " + id + " not found");
        }
        Movie movie = optionalMovie.get();

        if (videoKey != null) {
            movie.setVideoKey(videoKey);
            movie.setVideoStatus(VideoStatus.UPLOADED);
            log.info("Updated videoKey for movie: {}", id);
        }

        if (hlsUrl != null) {
            movie.setHlsUrl(hlsUrl);
            movie.setVideoStatus(VideoStatus.READY);
            log.info("Updated hlsUrl for movie: {}", id);
        }
    }

    private MovieResponse mapToMovieResponse(Movie movie) {
        return MovieResponse.builder()
                .id(movie.getId() != null ? movie.getId() : null)
                .title(movie.getTitle() != null ? movie.getTitle() : null)
                .description(movie.getDescription() != null ? movie.getDescription() : null)
                .genre(movie.getGenre() != null ? movie.getGenre().name() : null)
                .director(movie.getDirector() != null ? movie.getDirector() : null)
                .cast(movie.getCast() != null ? movie.getCast() : null)
                .releaseYear(movie.getReleaseYear() != null ? movie.getReleaseYear() : null)
                .rating(movie.getRating() != null ? movie.getRating() : null)
                .thumbnailUrl(movie.getThumbnailUrl() != null ? movie.getThumbnailUrl() : null)
                .durationInMinutes(movie.getDurationInMinutes() != null ? movie.getDurationInMinutes() : null)
                .videoKey(movie.getVideoKey() != null ? movie.getVideoKey() : null)
                .hlsUrl(movie.getHlsUrl() != null ? movie.getHlsUrl() : null)
                .videoStatus(movie.getVideoStatus() != null ? movie.getVideoStatus().name() : null)
                .createdAt(movie.getCreatedAt() != null ? movie.getCreatedAt() : null)
                .build();
    }
}
