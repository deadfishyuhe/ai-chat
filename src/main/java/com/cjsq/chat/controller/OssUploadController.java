package com.cjsq.chat.controller;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.oss.OssProperties;
import com.cjsq.chat.commons.oss.OssUtils;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;

/**
 * OSS 上传完整调用示例：上传文件、获取公网 URL、按 objectKey 删除。
 * <p>
 * 使用方式：注入 OssProperties，在所有需要的地方把 ossProperties 作为第一个参数传给 OssUtils。
 */
@RestController
@RequestMapping("/app/oss")
public class OssUploadController {

    private static final Logger log = LoggerFactory.getLogger(OssUploadController.class);

    private static final DateTimeFormatter DATE_DIR = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    @Autowired
    private OssProperties ossProperties;

    /**
     * 上传文件到 OSS，返回 objectKey 与公网访问 URL。
     * <p>
     * 请求：POST multipart/form-data，参数名 file。
     * 返回：data.objectKey、data.url（若配置了 OSS_PUBLIC_DOMAIN）。
     */
    @PostMapping("/upload.do")
    public Result upload(@RequestParam(value = "file", required = true) MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "请选择要上传的文件");
        }
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || originalFilename.isEmpty()) {
            originalFilename = "file";
        }
        // 生成 objectKey：upload/年/月/日/uuid_原文件名，避免重名
        String dateDir = LocalDate.now().format(DATE_DIR);
        String safeName = UUID.randomUUID().toString().replace("-", "").substring(0, 8) + "_" + originalFilename;
        String objectKey = "cjsq/common/" + safeName;

        String contentType = OssUtils.getContentTypeByFilename(originalFilename);
        try {
            try (InputStream in = file.getInputStream()) {
                OssUtils.upload(ossProperties, objectKey, in, file.getSize(), contentType);
            }
            String url = OssUtils.buildUrl(ossProperties, objectKey);
            Map<String, Object> data = new HashMap<>();
            data.put("objectKey", objectKey);
            data.put("url", url);
            return ResultUtil.success(data);
        } catch (Exception e) {
            log.error("[OSS] upload failed file={}", originalFilename, e);
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "上传失败: " + e.getMessage());
        }
    }

    /**
     * 根据 objectKey 删除 OSS 上的文件。
     * <p>
     * 请求：POST，参数 objectKey（即上传接口返回的 data.objectKey）。
     */
    @PostMapping("/delete.do")
    public Result delete(@RequestParam(value = "objectKey", required = true) String objectKey) {
        if (objectKey == null || objectKey.trim().isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "objectKey 不能为空");
        }
        objectKey = objectKey.trim();
        boolean deleted = OssUtils.delete(ossProperties, objectKey);
        if (deleted) {
            return ResultUtil.success();
        }
        return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "删除失败或文件不存在");
    }

    /**
     * 根据 objectKey 仅生成公网访问 URL（不上传）。
     * <p>
     * 请求：GET 或 POST，参数 objectKey。
     */
    @PostMapping("/url.do")
    public Result buildUrl(@RequestParam(value = "objectKey", required = true) String objectKey) {
        if (objectKey == null || objectKey.trim().isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "objectKey 不能为空");
        }
        String url = OssUtils.buildUrl(ossProperties, objectKey.trim());
        if (url == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "未配置 OSS_PUBLIC_DOMAIN，无法生成 URL");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("objectKey", objectKey.trim());
        data.put("url", url);
        return ResultUtil.success(data);
    }
}
