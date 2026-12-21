package com.cjsq.chat.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.util.JSONUtils;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.AgentAcademicMaterialService;
import com.cjsq.chat.service.AgentCollectMaterialService;
import com.cjsq.chat.support.UserInfo;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 3.43 / 3.44 / 3.45 / 3.46 / 3.47 引导页资料收录等搜索相关接口。
 */
@RestController
@RequestMapping("/app/search")
public class SearchController {

    @Autowired
    private AgentCollectMaterialService agentCollectMaterialService;
    @Autowired
    private AgentAcademicMaterialService agentAcademicMaterialService;

    /**
     * 3.43 引导页第二步资料收录列表。
     * <p>
     * 无 info 业务参数；登录后由服务端调用第三方 API → 本批次入库 → 返回 data。
     * data：list(R)[{id,title,subTitle,url}]。
     */
    @PostMapping("/webList.do")
    public Result webList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            return ResultUtil.success(agentCollectMaterialService.getWebList(userInfo.getUid()));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.44 网络资料收录列表。
     * <p>
     * 参数（info JSON）：personName(R)、personDesc(R)。
     * 与 webList 相同流程，Dify topic 使用入参名称与简介，非库内专家资料。
     * 返回 data.list[{id,title,subTitle,url}]。
     */
    @PostMapping("/web2List.do")
    public Result web2List(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        String personName = MapUtils.getString(json, "personName");
        String personDesc = MapUtils.getString(json, "personDesc");
        if (personName == null || personName.trim().isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "personName不能为空");
        }
        if (personDesc == null || personDesc.trim().isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "personDesc不能为空");
        }
        try {
            return ResultUtil.success(agentCollectMaterialService.getWeb2List(
                    userInfo.getUid(), personName.trim(), personDesc.trim()));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 将选中收录 content 转 txt 上传知识库（five_type=12 文件夹）。
     * <p>
     * 参数（info JSON）：idList(R) 收录 id 数组，如 [1,2,3]。
     * 返回 data：fileIds、successCount、failCount。
     */
    @PostMapping("/saveWebList.do")
    public Result saveWebList(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Object idListObj = json.get("idList");
        List<Long> idList = new ArrayList<>();
        if (idListObj instanceof List) {
            for (Object o : (List<?>) idListObj) {
                if (o instanceof Number) {
                    idList.add(((Number) o).longValue());
                }
            }
        }
        if (idList.isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "idList 不能为空");
        }
        try {
            return ResultUtil.success(agentCollectMaterialService.saveWebList(userInfo.getUid(), idList));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.45 引导页第三步学术资料列表。
     * <p>
     * 无 info 业务参数；登录后由服务端调用 Dify 学术工作流 → 本批次入库 → 返回 data.list。
     */
    @PostMapping("/academicList.do")
    public Result academicList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            return ResultUtil.success(agentAcademicMaterialService.getAcademicList(userInfo.getUid()));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.47 引导页第三步学术资料列表。
     * <p>
     * 参数（info JSON）：personName(R)、personDesc(R)。
     * 与 academicList 相同流程，Dify query 使用入参名称与简介。
     * 返回 data.list[{id,title,subTitle,url}]。
     */
    @PostMapping("/academic2List.do")
    public Result academic2List(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        String personName = MapUtils.getString(json, "personName");
        String personDesc = MapUtils.getString(json, "personDesc");
        if (personName == null || personName.trim().isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "personName不能为空");
        }
        if (personDesc == null || personDesc.trim().isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "personDesc不能为空");
        }
        try {
            return ResultUtil.success(agentAcademicMaterialService.getAcademic2List(
                    userInfo.getUid(), personName.trim(), personDesc.trim()));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.46 将选中学术资料 PDF（url_link）下载上传 OSS 并入队 Dify 知识库（five_type=12）；失败写入学术资料表。
     * <p>
     * 参数（info JSON）：idList(R) 学术资料 id 数组，如 [1,2,3]。
     */
    @PostMapping("/saveAcademicList.do")
    public Result saveAcademicList(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        UserInfo userInfo = resolveUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Object idListObj = json.get("idList");
        List<Long> idList = new ArrayList<>();
        if (idListObj instanceof List) {
            for (Object o : (List<?>) idListObj) {
                if (o instanceof Number) {
                    idList.add(((Number) o).longValue());
                }
            }
        }
        if (idList.isEmpty()) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "idList 不能为空");
        }
        try {
            return ResultUtil.success(agentAcademicMaterialService.saveAcademicList(userInfo.getUid(), idList));
        } catch (BizException e) {
            return ResultUtil.error(
                    e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    private static UserInfo resolveUser(HttpServletRequest request, Map<String, Object> map) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        return userInfo;
    }
}
