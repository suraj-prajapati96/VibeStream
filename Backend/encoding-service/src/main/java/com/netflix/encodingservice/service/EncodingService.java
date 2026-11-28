
package com.netflix.encodingservice.service;

import com.netflix.encodingservice.event.VideoEncodedEvent;
import com.netflix.encodingservice.event.VideoUploadedEvent;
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

@Service
@Slf4j
@RequiredArgsConstructor
public class EncodingService {

    private final S3Client s3Client;
    private final KafkaTemplate<String, VideoEncodedEvent> kafkaTemplate;

    @Value("${aws.s3.bucket.name}")
    private String bucketName;

    @Value("${encoding.base.path}")
    private String basePath;

    @Value("${ffmpeg.path}")
    private String ffmpegPath;

    private static final String VIDEO_ENCODED_TOPIC = "video.encoded";

    private static final List<int[]> VIDEO_QUALITIES = Arrays.asList(
            new int[]{1920, 5000, 1080},
            new int[]{1280, 2800, 720},
            new int[]{854, 1200, 480},
            new int[]{640, 800, 360}
    );

    public void encodeVideo(VideoUploadedEvent event) {

        String movieId = event.getMovieId();

        log.info("Starting encoding process for movie: {}", movieId);

        String jobPath = basePath + File.separator + movieId;
        String encodedPath = jobPath + File.separator + "encoded";

        try {

            // Step 1: Create directories

            Files.createDirectories(Paths.get(encodedPath));

            // Step 2: Download original video from S3

            String localVideoPath = jobPath + File.separator + "raw_video.mp4";

            downloadFromS3(event.getVideoKey(), localVideoPath);

            log.info("Raw video downloaded successfully: {}", localVideoPath);

            // Step 3: Encode video into multiple qualities

            for (int[] quality : VIDEO_QUALITIES) {

                int width = quality[0];
                int bitrate = quality[1];
                int height = quality[2];

                // FIX: All quality directories inside encoded/

                String qualityDir = encodedPath + File.separator + height + "p";

                Files.createDirectories(Paths.get(qualityDir));

                encodedToHLS(
                        localVideoPath,
                        qualityDir,
                        width,
                        height,
                        bitrate
                );

                log.info("Encoded {}p successfully", height);
            }

            // Step 4: Generate master playlist

            String masterPlaylistPath = encodedPath + File.separator + "master.m3u8";

            generateMasterPlaylist(masterPlaylistPath);

            log.info("Master playlist generated successfully");

            // Step 5: Upload all encoded files recursively to S3

            String encodedPrefix = "encoded/" + movieId + "/";

            uploadEncodedFilesToS3(encodedPath, encodedPrefix);

            log.info("All encoded files uploaded successfully to S3");

            // Step 6: Generate master playlist URL

            String masterPlaylistKey = encodedPrefix + "master.m3u8";

            String hlsUrl = "https://" + bucketName
                    + ".s3.eu-north-1.amazonaws.com/"
                    + masterPlaylistKey;

            // Step 7: Publish success event to Kafka

            VideoEncodedEvent encodedEvent = new VideoEncodedEvent(
                    movieId,
                    hlsUrl,
                    masterPlaylistKey,
                    true,
                    null
            );

            kafkaTemplate.send(
                    VIDEO_ENCODED_TOPIC,
                    movieId,
                    encodedEvent
            );

            log.info("VideoEncodedEvent published successfully for movie: {}", movieId);

        } catch (Exception e) {

            log.error("Encoding failed for movie: {}", movieId, e);

            // Publish failure event

            VideoEncodedEvent failureEvent = new VideoEncodedEvent(
                    movieId,
                    null,
                    null,
                    false,
                    e.getMessage()
            );

            kafkaTemplate.send(
                    VIDEO_ENCODED_TOPIC,
                    movieId,
                    failureEvent
            );

        } finally {

            // Step 8: Cleanup temporary files

            cleanupTempFiles(jobPath);
        }
    }

    // Download original video from S3

    private void downloadFromS3(String s3Key, String localPath) {

        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .build();

        s3Client.getObject(request, Paths.get(localPath));
    }

    // Encode video into HLS format using FFmpeg

    private void encodedToHLS(
            String inputPath,
            String outputDir,
            int width,
            int height,
            int bitrate
    ) throws IOException, InterruptedException {

        String playlistPath = outputDir + File.separator + "playlist.m3u8";

        // FIX: Correct segment path

        String segmentPattern = outputDir + File.separator + "segment_%03d.ts";

        List<String> command = Arrays.asList(
                ffmpegPath,
                "-y",
                "-i", inputPath,
                "-vf", "scale=" + width + ":" + height,
                "-c:v", "libx264",
                "-b:v", bitrate + "k",
                "-c:a", "aac",
                "-b:a", "128k",
                "-hls_time", "10",
                "-hls_list_size", "0",
                "-hls_playlist_type", "vod",
                "-hls_flags", "independent_segments",
                "-hls_segment_filename", segmentPattern,
                "-f", "hls",
                playlistPath
        );

        ProcessBuilder processBuilder = new ProcessBuilder(command);

        processBuilder.redirectErrorStream(true);
        processBuilder.inheritIO();

        Process process = processBuilder.start();

        int exitCode = process.waitFor();

        if (exitCode != 0) {

            throw new RuntimeException(
                    "FFmpeg encoding failed with exitCode: " + exitCode
            );
        }

        // Verify generated playlist

        if (!Files.exists(Paths.get(playlistPath))) {

            throw new RuntimeException(
                    "HLS playlist was not generated for " + height + "p"
            );
        }

        // Verify generated segments

        try (Stream<Path> files = Files.list(Paths.get(outputDir))) {

            boolean hasSegments = files.anyMatch(
                    file -> file.getFileName().toString().endsWith(".ts")
            );

            if (!hasSegments) {

                throw new RuntimeException(
                        "No TS segments generated for " + height + "p"
                );
            }
        }

        log.info("HLS encoding completed for {}p", height);
    }

    // Generate master HLS playlist

    private void generateMasterPlaylist(String masterPlaylistPath)
            throws IOException {

        StringBuilder master = new StringBuilder();

        master.append("#EXTM3U\n");
        master.append("#EXT-X-VERSION:3\n\n");

        for (int[] quality : VIDEO_QUALITIES) {

            int width = quality[0];
            int bitrate = quality[1];
            int height = quality[2];

            master.append("#EXT-X-STREAM-INF:BANDWIDTH=")
                    .append((bitrate + 128) * 1000)
                    .append(",RESOLUTION=")
                    .append(width)
                    .append("x")
                    .append(height)
                    .append("\n");

            master.append(height)
                    .append("p/playlist.m3u8\n\n");
        }

        Files.writeString(
                Paths.get(masterPlaylistPath),
                master.toString()
        );

        log.info("Master playlist created: {}", masterPlaylistPath);
    }

    // Upload all files and subdirectories recursively to S3

    private void uploadEncodedFilesToS3(
            String localDir,
            String s3Prefix
    ) throws IOException {

        Path rootPath = Paths.get(localDir)
                .toAbsolutePath()
                .normalize();

        if (!Files.exists(rootPath)) {

            throw new RuntimeException(
                    "Encoded directory does not exist: " + rootPath
            );
        }

        int uploadedCount = 0;

        try (Stream<Path> paths = Files.walk(rootPath)) {

            for (Path file : (Iterable<Path>) paths
                    .filter(Files::isRegularFile)::iterator) {

                // Get relative file path

                String relativePath = rootPath
                        .relativize(file)
                        .toString()
                        .replace("\\", "/");

                // Generate S3 object key

                String s3Key = s3Prefix + relativePath;

                // Determine content type

                String contentType;

                if (relativePath.endsWith(".m3u8")) {

                    contentType = "application/vnd.apple.mpegurl";

                } else if (relativePath.endsWith(".ts")) {

                    contentType = "video/mp2t";

                } else {

                    contentType = "application/octet-stream";
                }

                // Create S3 upload request

                PutObjectRequest request = PutObjectRequest.builder()
                        .bucket(bucketName)
                        .key(s3Key)
                        .contentType(contentType)
                        .build();

                // Upload file to S3

                s3Client.putObject(
                        request,
                        RequestBody.fromFile(file)
                );

                uploadedCount++;

                log.info("Uploaded to S3: {}", s3Key);
            }
        }

        if (uploadedCount == 0) {

            throw new RuntimeException(
                    "No encoded files found to upload"
            );
        }

        log.info("Total files uploaded to S3: {}", uploadedCount);
    }

    // Cleanup temporary files

    private void cleanupTempFiles(String jobPath) {

        try {

            Path dirPath = Paths.get(jobPath);

            if (Files.exists(dirPath)) {

                try (Stream<Path> paths = Files.walk(dirPath)) {

                    paths.sorted(Comparator.reverseOrder())
                            .map(Path::toFile)
                            .forEach(File::delete);
                }

                log.info(
                        "Temporary files cleaned up for job: {}",
                        jobPath
                );
            }

        } catch (IOException e) {

            log.warn(
                    "Failed to cleanup temporary files: {}",
                    e.getMessage()
            );
        }
    }
}
