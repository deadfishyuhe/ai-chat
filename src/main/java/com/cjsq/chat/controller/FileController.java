package com.cjsq.chat.controller;

import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.ImageUploadService;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.3 图片上传获取 url。
 */
@RestController
@RequestMapping("/app/file")
public class FileController {

    @Autowired
    private ImageUploadService imageUploadService;

    /**
     * 3.3 图片上传获取 url，仅支持 jpg/jpeg/png，单张不超过 5MB。
     * <p>
     * 请求：multipart/form-data，file(文件数组 R)，info JSON：path(R) 如 cjsq_img/common/
     *
     * @return data.imgsUrl 完整 URL，多个逗号分隔
     */
    @RequestMapping("/getImagesUrl.do")
    public Result getImagesUrl(HttpServletRequest request, Map<String, Object> map, String info,
            @RequestParam(value = "file", required = false) MultipartFile[] file) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String path = MapUtils.getString(json, "path");
        if (StringUtil.isEmpty(path)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "path为空");
        }
        try {
            Map<String, Object> data = imageUploadService.uploadImages(path, file);
            return ResultUtil.success(data);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }
}
