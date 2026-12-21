package com.cjsq.chat.controller;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.ExpertSvcAftersaleService;
import com.cjsq.chat.service.ExpertSvcBillService;
import com.cjsq.chat.service.ExpertSvcOrderService;
import com.cjsq.chat.service.ExpertSvcPackageService;
import com.cjsq.chat.service.ExpertSvcWalletService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 专家服务包用户端接口（切片 2～5、7～8：模板商品、下单支付、履约、售后、钱包提现、账户账单）。
 */
@RestController
@RequestMapping("/app/expertService")
public class ExpertServiceController {

    @Autowired
    private ExpertSvcPackageService expertSvcPackageService;
    @Autowired
    private ExpertSvcOrderService expertSvcOrderService;
    @Autowired
    private ExpertSvcAftersaleService expertSvcAftersaleService;
    @Autowired
    private ExpertSvcWalletService expertSvcWalletService;
    @Autowired
    private ExpertSvcBillService expertSvcBillService;

    /**
     * 3.1 专家主页已上架商品列表。游客可调。
     */
    @PostMapping("/agentPackageList.do")
    public Result agentPackageList(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcPackageService.agentPackageList(MapUtils.getInteger(json, "agentId")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.4 服务包详情。上架和下架都可查看。游客可调。
     */
    @PostMapping("/packageDetail.do")
    public Result packageDetail(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcPackageService.packageDetail(MapUtils.getInteger(json, "packageId")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.14 可选模板列表。
     */
    @PostMapping("/templateList.do")
    public Result templateList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            Date date = parsePageDate(MapUtils.getString(json, "date"));
            return ResultUtil.success(expertSvcPackageService.templateList(userInfo.getUid(),
                    MapUtils.getInteger(json, "pageSize"), MapUtils.getInteger(json, "pageNum"), date));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.48 模板详情。
     */
    @PostMapping("/templateDetail.do")
    public Result templateDetail(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcPackageService.templateDetail(userInfo.getUid(),
                    MapUtils.getInteger(json, "templateId")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.15 专家全部商品列表。
     */
    @PostMapping("/myPackageList.do")
    public Result myPackageList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            Date date = parsePageDate(MapUtils.getString(json, "date"));
            return ResultUtil.success(expertSvcPackageService.myPackageList(userInfo.getUid(),
                    MapUtils.getInteger(json, "pageSize"), MapUtils.getInteger(json, "pageNum"), date));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.16 从模板新建服务包。保存后即为上架。
     */
    @PostMapping("/savePackage.do")
    public Result savePackage(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcPackageService.savePackage(userInfo.getUid(), json));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.47 编辑商品。不改变上下架。
     */
    @PostMapping("/updatePackage.do")
    public Result updatePackage(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcPackageService.updatePackage(userInfo.getUid(), json));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.17 商品上下架。
     */
    @PostMapping("/packageShelf.do")
    public Result packageShelf(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcPackageService.packageShelf(userInfo.getUid(),
                    MapUtils.getInteger(json, "packageId"), MapUtils.getInteger(json, "status")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.5 创建订单。待支付，不写账单，不生成支付流水。
     */
    @PostMapping("/createOrder.do")
    public Result createOrder(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            String platCode = userInfo.getPlatCode();
            return ResultUtil.success(expertSvcOrderService.createOrder(userInfo.getUid(), platCode, json));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.7 我的订单列表。
     */
    @PostMapping("/orderList.do")
    public Result orderList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            Date date = parsePageDate(MapUtils.getString(json, "date"));
            return ResultUtil.success(expertSvcOrderService.orderList(userInfo.getUid(),
                    MapUtils.getInteger(json, "tab"), MapUtils.getInteger(json, "pageSize"),
                    MapUtils.getInteger(json, "pageNum"), date));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.80 订单最大可申请退款金额。不返回 canApplyRefund。
     */
    @PostMapping("/maxRefundAmount.do")
    public Result maxRefundAmount(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcOrderService.maxRefundAmount(userInfo.getUid(),
                    MapUtils.getString(json, "orderNo")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.54 获取待接单联系信息。
     */
    @PostMapping("/getContact.do")
    public Result getContact(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(
                    expertSvcOrderService.getContact(userInfo.getUid(), MapUtils.getString(json, "orderNo")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.9 修改待接单联系信息。
     */
    @PostMapping("/updateContact.do")
    public Result updateContact(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            expertSvcOrderService.updateContact(userInfo.getUid(), json);
            return ResultUtil.success();
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.10 接单前全额退款。
     */
    @PostMapping("/applyFullRefund.do")
    public Result applyFullRefund(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcOrderService.applyFullRefund(userInfo.getUid(),
                    MapUtils.getString(json, "orderNo")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.12 催促联系。
     */
    @PostMapping("/urgeContact.do")
    public Result urgeContact(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            expertSvcOrderService.urgeContact(userInfo.getUid(), MapUtils.getString(json, "orderNo"));
            return ResultUtil.success();
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.13 用户验收。
     */
    @PostMapping("/accept.do")
    public Result accept(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            expertSvcOrderService.accept(userInfo.getUid(), MapUtils.getString(json, "orderNo"));
            return ResultUtil.success();
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.18 承接订单列表。
     */
    @PostMapping("/providerOrderList.do")
    public Result providerOrderList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            Date date = parsePageDate(MapUtils.getString(json, "date"));
            return ResultUtil.success(expertSvcOrderService.providerOrderList(userInfo.getUid(),
                    MapUtils.getInteger(json, "tab"), MapUtils.getInteger(json, "pageSize"),
                    MapUtils.getInteger(json, "pageNum"), date));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.20 确认接单。
     */
    @PostMapping("/acceptOrder.do")
    public Result acceptOrder(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            expertSvcOrderService.acceptOrder(userInfo.getUid(), MapUtils.getString(json, "orderNo"));
            return ResultUtil.success();
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.21 婉拒订单。
     */
    @PostMapping("/rejectOrder.do")
    public Result rejectOrder(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(
                    expertSvcOrderService.rejectOrder(userInfo.getUid(), MapUtils.getString(json, "orderNo")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.22 提交服务结果。
     */
    @PostMapping("/submitResult.do")
    public Result submitResult(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(
                    expertSvcOrderService.submitResult(userInfo.getUid(), MapUtils.getString(json, "orderNo")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.55 接单后申请退款（只建售后）。
     */
    @PostMapping("/applyAftersale.do")
    public Result applyAftersale(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcAftersaleService.applyAftersale(userInfo.getUid(), json));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.78 退款详情（用户端）。
     */
    @PostMapping("/refundDetail.do")
    public Result refundDetail(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcAftersaleService.refundDetail(userInfo.getUid(),
                    MapUtils.getString(json, "orderNo")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.79 退款详情（专家/律师端）。
     */
    @PostMapping("/providerRefundDetail.do")
    public Result providerRefundDetail(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcAftersaleService.providerRefundDetail(userInfo.getUid(),
                    MapUtils.getString(json, "orderNo")));
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.77 撤销售后。
     */
    @PostMapping("/cancelAftersale.do")
    public Result cancelAftersale(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            expertSvcAftersaleService.cancelAftersale(userInfo.getUid(), json);
            return ResultUtil.success();
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.11 平台申诉。
     */
    @PostMapping("/applyAppeal.do")
    public Result applyAppeal(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            expertSvcAftersaleService.applyAppeal(userInfo.getUid(), json);
            return ResultUtil.success();
        } catch (BizException e) {
            return toError(e);
        }
    }

    /**
     * 3.23 专家审核售后。
     */
    @PostMapping("/reviewAftersale.do")
    public Result reviewAftersale(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            expertSvcAftersaleService.reviewAftersale(userInfo.getUid(), json);
            return ResultUtil.success();
        } catch (BizException e) {
            return toError(e);
        }
    }

    @PostMapping("/expertRealnameSubmit.do")
    public Result expertRealnameSubmit(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcWalletService.expertRealnameSubmit(uid, json)));
    }

    /** 3.73 获取专家实名认证信息（脱敏） */
    @PostMapping("/expertRealnameInfo.do")
    public Result expertRealnameInfo(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcWalletService.expertRealnameInfo(uid)));
    }

    @PostMapping("/bankList.do")
    public Result bankList(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        try {
            return ResultUtil.success(expertSvcWalletService.bankList());
        } catch (BizException e) {
            return toError(e);
        }
    }

    @PostMapping("/expertBankSave.do")
    public Result expertBankSave(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcWalletService.expertBankSave(uid, json)));
    }

    @PostMapping("/expertBankList.do")
    public Result expertBankList(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcWalletService.expertBankList(uid)));
    }

    @PostMapping("/expertBankUnbind.do")
    public Result expertBankUnbind(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) -> {
            expertSvcWalletService.expertBankUnbind(uid, MapUtils.getInteger(json, "bankInfoId"));
            return ResultUtil.success();
        });
    }

    @PostMapping("/expertPayPwdSet.do")
    public Result expertPayPwdSet(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcWalletService.expertPayPwdSet(uid, json, ip, clientFlag)));
    }

    @PostMapping("/expertPayPwdUpdate.do")
    public Result expertPayPwdUpdate(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) -> {
            expertSvcWalletService.expertPayPwdUpdate(uid, json, ip, clientFlag);
            return ResultUtil.success();
        });
    }

    @PostMapping("/expertPayPwdReset.do")
    public Result expertPayPwdReset(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) -> {
            expertSvcWalletService.expertPayPwdReset(uid, json, ip, clientFlag);
            return ResultUtil.success();
        });
    }

    @PostMapping("/expertAccountStatus.do")
    public Result expertAccountStatus(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcWalletService.expertAccountStatus(uid)));
    }

    /** 3.57 普通专家工作台 */
    @PostMapping("/expertWorkbench.do")
    public Result expertWorkbench(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcWalletService.expertWorkbench(uid)));
    }

    @PostMapping("/expertWithdrawApply.do")
    public Result expertWithdrawApply(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) -> {
            expertSvcWalletService.expertWithdrawApply(uid, json, ip, clientFlag);
            return ResultUtil.success();
        });
    }

    @PostMapping("/myFirm.do")
    public Result myFirm(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcWalletService.myFirm(uid)));
    }

    @PostMapping("/firmAccount.do")
    public Result firmAccount(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcWalletService.firmAccount(uid, MapUtils.getInteger(json, "firmId"))));
    }

    @PostMapping("/firmBankList.do")
    public Result firmBankList(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcWalletService.firmBankList(uid, MapUtils.getInteger(json, "firmId"))));
    }

    @PostMapping("/firmWithdrawApply.do")
    public Result firmWithdrawApply(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) -> {
            expertSvcWalletService.firmWithdrawApply(uid, json, ip, clientFlag);
            return ResultUtil.success();
        });
    }

    /** 3.58 普通专家个人账户 */
    @PostMapping("/expertAccount.do")
    public Result expertAccount(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.expertAccount(uid)));
    }

    /** 3.59 专家未入账账单明细 */
    @PostMapping("/expertPendingBillList.do")
    public Result expertPendingBillList(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.expertPendingBillList(uid,
                        MapUtils.getInteger(json, "pageSize"), MapUtils.getInteger(json, "pageNum"),
                        parsePageDate(MapUtils.getString(json, "date")))));
    }

    /** 3.36 专家已入账账单明细 */
    @PostMapping("/expertWalletFlowList.do")
    public Result expertWalletFlowList(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.expertWalletFlowList(uid,
                        MapUtils.getInteger(json, "pageSize"), MapUtils.getInteger(json, "pageNum"),
                        parsePageDate(MapUtils.getString(json, "date")))));
    }

    /** 3.81 结算与提现规则。不校验登录身份，文案来自数据库 */
    @PostMapping("/settleRule.do")
    public Result settleRule(String info) {
        try {
            JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            return ResultUtil.success(expertSvcBillService.settleRule());
        } catch (BizException e) {
            return toError(e);
        }
    }

    /** 3.63 律师工作台 */
    @PostMapping("/lawyerWorkbench.do")
    public Result lawyerWorkbench(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.lawyerWorkbench(uid)));
    }

    /** 3.64 律师分账账单账户 */
    @PostMapping("/lawyerAccount.do")
    public Result lawyerAccount(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.lawyerAccount(uid)));
    }

    /** 3.65 律师已入账账单明细 */
    @PostMapping("/lawyerBillList.do")
    public Result lawyerBillList(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.lawyerBillList(uid,
                        MapUtils.getInteger(json, "pageSize"), MapUtils.getInteger(json, "pageNum"),
                        parsePageDate(MapUtils.getString(json, "date")))));
    }

    /** 3.68 律师未入账账单明细 */
    @PostMapping("/lawyerPendingBillList.do")
    public Result lawyerPendingBillList(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.lawyerPendingBillList(uid,
                        MapUtils.getInteger(json, "pageSize"), MapUtils.getInteger(json, "pageNum"),
                        parsePageDate(MapUtils.getString(json, "date")))));
    }

    /** 3.72 律所工作台 */
    @PostMapping("/firmWorkbench.do")
    public Result firmWorkbench(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.firmWorkbench(uid, MapUtils.getInteger(json, "firmId"))));
    }

    /** 3.69 律所未入账账单明细 */
    @PostMapping("/firmPendingBillList.do")
    public Result firmPendingBillList(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.firmPendingBillList(uid,
                        MapUtils.getInteger(json, "firmId"), MapUtils.getInteger(json, "agentId"),
                        MapUtils.getInteger(json, "pageSize"), MapUtils.getInteger(json, "pageNum"),
                        parsePageDate(MapUtils.getString(json, "date")))));
    }

    /** 3.70 律所贡献律师列表（未入账+已入账合并去重；billScope 忽略） */
    @PostMapping("/firmContributorList.do")
    public Result firmContributorList(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.firmContributorList(uid,
                        MapUtils.getInteger(json, "firmId"))));
    }

    /** 3.41 律所已入账账单明细 */
    @PostMapping("/firmWalletFlowList.do")
    public Result firmWalletFlowList(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.firmWalletFlowList(uid,
                        MapUtils.getInteger(json, "firmId"), MapUtils.getInteger(json, "agentId"),
                        MapUtils.getInteger(json, "pageSize"), MapUtils.getInteger(json, "pageNum"),
                        parsePageDate(MapUtils.getString(json, "date")))));
    }

    /** 3.67 未入账账单详情 */
    @PostMapping("/pendingBillDetail.do")
    public Result pendingBillDetail(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.pendingBillDetail(uid,
                        MapUtils.getString(json, "orderNo"), MapUtils.getInteger(json, "firmId"))));
    }

    /** 3.71 已入账账单详情 */
    @PostMapping("/settledBillDetail.do")
    public Result settledBillDetail(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) -> {
            Long billDetailId = null;
            Object raw = json.get("billDetailId");
            if (raw instanceof Number) {
                billDetailId = ((Number) raw).longValue();
            } else if (raw != null && !StringUtil.trimToEmpty(String.valueOf(raw)).isEmpty()) {
                try {
                    billDetailId = Long.parseLong(String.valueOf(raw).trim());
                } catch (NumberFormatException e) {
                    throw new BizException(ExceptionConst.BIZ_COMMON_ERROR, "billDetailId 格式不正确");
                }
            }
            return ResultUtil.success(expertSvcBillService.settledBillDetail(uid, billDetailId,
                    MapUtils.getInteger(json, "firmId")));
        });
    }

    /** 3.74 专家账单明细导出 */
    @PostMapping("/expertBillExport.do")
    public Result expertBillExport(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.expertBillExport(uid,
                        MapUtils.getInteger(json, "billScope"))));
    }

    /** 3.75 律师账单明细导出 */
    @PostMapping("/lawyerBillExport.do")
    public Result lawyerBillExport(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.lawyerBillExport(uid,
                        MapUtils.getInteger(json, "billScope"))));
    }

    /** 3.76 律所账单明细导出 */
    @PostMapping("/firmBillExport.do")
    public Result firmBillExport(HttpServletRequest request, Map<String, Object> map, String info) {
        return walletCall(request, map, info, (uid, json, ip, clientFlag) ->
                ResultUtil.success(expertSvcBillService.firmBillExport(uid,
                        MapUtils.getInteger(json, "firmId"), MapUtils.getInteger(json, "billScope"),
                        MapUtils.getInteger(json, "agentId"))));
    }

    private Result walletCall(HttpServletRequest request, Map<String, Object> map, String info, WalletAction action) {
        UserInfo userInfo = currentUser(request, map);
        if (userInfo == null || userInfo.getUid() == null) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
        }
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info != null ? info : "{}");
        } catch (Exception e) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        try {
            String ip = StringUtil.trimToEmpty((String) request.getAttribute("ip"));
            String clientFlag = userInfo.getClientFlag();
            return action.run(userInfo.getUid(), json, ip, clientFlag);
        } catch (BizException e) {
            return toError(e);
        }
    }

    @FunctionalInterface
    private interface WalletAction {
        Result run(Integer uid, Map<String, Object> json, String ip, String clientFlag);
    }

    private static UserInfo currentUser(HttpServletRequest request, Map<String, Object> map) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        return userInfo;
    }

    private static Date parsePageDate(String dateText) {
        if (StringUtil.trimToEmpty(dateText).isEmpty()) {
            return null;
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(dateText.trim());
        } catch (ParseException e) {
            throw new BizException(ExceptionConst.BIZ_COMMON_ERROR, "date 格式不正确");
        }
    }

    private static Result toError(BizException e) {
        return ResultUtil.error(
                e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                e.getMessage());
    }
}
