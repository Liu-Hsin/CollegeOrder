package com.collegeorder.file;

import com.collegeorder.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 图片上传。仅管理员与商家可调用（见 SecurityConfig）。
 */
@RestController
@RequestMapping("/api/upload")
@RequiredArgsConstructor
public class UploadController {

    private final FileStorageService fileStorageService;

    @PostMapping("/image")
    public ApiResponse<UploadedImage> image(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(new UploadedImage(fileStorageService.store(file)));
    }

    public record UploadedImage(String url) {
    }
}
