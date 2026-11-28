package com.netflix.encodingservice.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class VideoEncodedEvent {
    private String movieId;
    private String hlsUrl;              // Master playlist URL for streaming
    private String masterPlaylistKey;   // S3 Key if master.m3u8
    private boolean success;
    private String errorMessage;        // If encoding failed
}
