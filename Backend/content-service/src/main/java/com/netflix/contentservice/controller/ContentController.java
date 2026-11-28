package com.netflix.contentservice.controller;

import com.netflix.contentservice.dto.MovieRequest;
import com.netflix.contentservice.dto.MovieResponse;
import com.netflix.contentservice.model.Genre;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.netflix.contentservice.service.ContentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/movies")
@RequiredArgsConstructor
@Slf4j
public class ContentController {

    private final ContentService contentService;
    //Add new movie to catalog
    @PostMapping
    public ResponseEntity<MovieResponse> addMovie(
            @Valid @RequestBody MovieRequest movieRequest){
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(contentService.addMovie(movieRequest));
    }

    //Get All Movies
    @GetMapping
    public ResponseEntity<List<MovieResponse>> getAllMovie(){
        return ResponseEntity.ok(contentService.getAllMovies());
    }

    //Get Movies by genre
    @GetMapping("/genre/{genre}")
    public ResponseEntity<List<MovieResponse>> getMoviesByGenre(
            @PathVariable Genre genre){
        return ResponseEntity.ok(contentService.getAllMoviesByGenre(genre));
    }

    //Get Movies by movieId
    @GetMapping("/{movieId}")
    public ResponseEntity<MovieResponse> getMoviesById(@PathVariable String movieId){
        return ResponseEntity.ok(contentService.getMoviesById(movieId));
    }

    @GetMapping("/search")
    public ResponseEntity<List<MovieResponse>> searchMovies(@RequestParam String title){
        return ResponseEntity.ok(contentService.searchMovies(title));
    }
}
