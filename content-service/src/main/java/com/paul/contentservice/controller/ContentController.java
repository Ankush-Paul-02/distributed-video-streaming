package com.paul.contentservice.controller;

import com.paul.contentservice.dto.MovieRequest;
import com.paul.contentservice.dto.MovieResponse;
import com.paul.contentservice.service.MovieService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/movies")
public class ContentController {

    private final MovieService movieService;

    @PostMapping("/create")
    public ResponseEntity<MovieResponse> createMovie(@Valid @RequestBody MovieRequest movieRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).body(movieService.createMovie(movieRequest));
    }

    @GetMapping("/all")
    public ResponseEntity<List<MovieResponse>> findAllMovies() {
        return ResponseEntity.ok(movieService.findAllMovies());
    }

    @GetMapping("/{id}")
    public ResponseEntity<MovieResponse> findMovieById(@PathVariable String id) {
        return ResponseEntity.ok(movieService.findMovieById(id));
    }

    @GetMapping("/genre/{genre}")
    public ResponseEntity<List<MovieResponse>> findMoviesByGenre(@PathVariable String genre) {
        return ResponseEntity.ok(movieService.findMoviesByGenre(genre));
    }

    @GetMapping("/search")
    public ResponseEntity<List<MovieResponse>> searchMovies(
            @RequestParam String title
    ) {
        return ResponseEntity.ok(movieService.searchMovies(title));
    }

    @PutMapping("/{id}/video")
    public ResponseEntity<String> updateMovieVideo(
            @PathVariable String id,
            @RequestParam(required = false) String videoKey,
            @RequestParam(required = false) String hlsUrl
    ) {
        if (videoKey == null && hlsUrl == null) {
            return ResponseEntity.badRequest().build();
        }

        movieService.updateMovieVideo(id, videoKey, hlsUrl);

        return ResponseEntity.ok("video updated");
    }
}
