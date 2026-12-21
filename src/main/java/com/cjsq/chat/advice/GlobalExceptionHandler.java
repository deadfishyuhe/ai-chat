package com.cjsq.chat.advice;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理：记录日志并返回统一错误 Result
 */
@RestControllerAdvice(basePackages = "com.cjsq.chat.controller")
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(IllegalArgumentException.class)
    public Result handleIllegalArgument(IllegalArgumentException e) {
        log.warn("[业务校验] {}", e.getMessage());
        return ResultUtil.error("100050", e.getMessage() != null ? e.getMessage() : "参数不合法");
    }

    @ExceptionHandler(BizException.class)
    public Result handleBizException(BizException e) {
        log.warn("[业务异常] code={}, msg={}", e.getErrorCode(), e.getMessage());
        String code = e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR;
        String msg = e.getMessage() != null ? e.getMessage() : "业务处理失败";
        return ResultUtil.error(code, msg);
    }

    @ExceptionHandler(Exception.class)
    public Result handleException(Exception e) {
        log.error("[系统异常] ", e);
        return ResultUtil.error("999999", "系统繁忙，请稍后重试");
    }
}
