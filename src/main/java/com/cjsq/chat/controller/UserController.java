package com.cjsq.chat.controller;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.redis.RedisUtils;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.constant.RedisKeyConstants;
import com.cjsq.chat.dao.UserAgentDao;
import com.cjsq.chat.dto.LoginUserDTO;
import com.cjsq.chat.dto.UserFlagsDataDTO;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.ImAccessTokenCacheService;
import com.cjsq.chat.service.LoginTokenValidator;
import com.cjsq.chat.service.UserService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;
import com.cjsq.chat.util.LoginTokenHeaderResolver;
import com.cjsq.chat.utils.LoadSysProperties;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 接口规范 3.3 用户登录
 * URL: /app/user/login.do
 * 支持 type=3 验证码，4/5 token，6 秒验，7 App微信已绑定，8 小程序一键登录，9 小程序已绑定登录
 */
@RestController
@RequestMapping("/app/user")
public class UserController {

    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    @Autowired
    private UserService userService;
    @Autowired
    private UserAgentDao userAgentDao;
    @Autowired
    private RedisUtils redisUtils;
    @Autowired
    private LoginTokenValidator loginTokenValidator;
    @Autowired
    private ImAccessTokenCacheService imAccessTokenCacheService;

    @RequestMapping("/login.do")
    public Result login(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info);
        } catch (Exception e) {
            log.warn("[login] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        Integer type = MapUtils.getInteger(json, "type");
        if (type == null) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "type为空");
        }
        if (type != 3 && type != 4 && type != 5 && type != 6 && type != 7 && type != 8 && type != 9 && type != 10) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "不支持的登录方式");
        }
        String account = StringUtil.trimToEmpty(MapUtils.getString(json, "account"));
        String captcha = type == 3 ? StringUtil.trimToEmpty(MapUtils.getString(json, "captcha")) : null;
        String loginToken =  StringUtil.trimToEmpty(MapUtils.getString(json, "loginToken"));
        String secToken = null;
        String opToken = null;
        String operator = null;
        String wxCode = null;
        String phoneCode = null;
        if (type == 3) {
            if (StringUtil.isEmpty(account)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "手机号为空");
            }
            if (account.length() < 11 || !StringUtil.isPhone(account)) {
                return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "手机号不合法");
            }
            if (StringUtil.isEmpty(captcha)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "验证码为空");
            }
        } else if(type == 4){
            if (StringUtil.isEmpty(loginToken)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "token为空");
            }
            if (StringUtil.isEmpty(account)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "手机号为空");
            }
            if (account.length() < 11 || !StringUtil.isPhone(account)) {
                return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "手机号不合法");
            }
        }else if(type == 5){
            if (StringUtil.isEmpty(loginToken)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "token为空");
            }
        } else if (type == 6) {
            secToken = StringUtil.trimToEmpty(MapUtils.getString(json, "token"));
            opToken = StringUtil.trimToEmpty(MapUtils.getString(json, "opToken"));
            operator = StringUtil.trimToEmpty(MapUtils.getString(json, "operator"));
            if (StringUtil.isEmpty(secToken)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "秒验token为空");
            }
            if (StringUtil.isEmpty(opToken)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "秒验opToken为空");
            }
            if (StringUtil.isEmpty(operator)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "秒验operator为空");
            }
        } else if (type == 7) {
            String unionid = StringUtil.trimToEmpty(MapUtils.getString(json, "unionid"));
            if (StringUtil.isEmpty(unionid)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "unionid为空");
            }
        } else if (type == 8) {
            wxCode = StringUtil.trimToEmpty(MapUtils.getString(json, "wxCode"));
            phoneCode = StringUtil.trimToEmpty(MapUtils.getString(json, "phoneCode"));
            if (StringUtil.isEmpty(wxCode)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "wxCode为空");
            }
            if (StringUtil.isEmpty(phoneCode)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "phoneCode为空");
            }
        } else if (type == 9) {
            wxCode = StringUtil.trimToEmpty(MapUtils.getString(json, "wxCode"));
            if (StringUtil.isEmpty(wxCode)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "loginCode为空");
            }
        } else if (type == 10) {
            String appleSub = StringUtil.trimToEmpty(MapUtils.getString(json, "appleSub"));
            if (StringUtil.isEmpty(appleSub)) {
                return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "appleSub为空");
            }
        }

        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        String unionidForLogin = type == 7 ? StringUtil.trimToEmpty(MapUtils.getString(json, "unionid")) : null;
        String appleSubForLogin = type == 10 ? StringUtil.trimToEmpty(MapUtils.getString(json, "appleSub")) : null;

        try {
            LoginUserDTO user = userService.login(type, account, captcha, loginToken,
                    userInfo != null ? userInfo.getClientFlag() : null, secToken, opToken, operator, unionidForLogin,
                    wxCode, phoneCode, userInfo != null ? userInfo.getPlatCode() : null, appleSubForLogin);
            if (user == null) {
                if (type == 4||type == 5) {
                    return ResultUtil.error(ExceptionConst.REFRESH_TOKEN_EXPIRE, "token失效");
                }
                if (type == 6 || type == 8) {
                    return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "一键登录失败");
                }
                if (type == 7 || type == 9) {
                    return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "微信登录失败");
                }
                if (type == 10) {
                    return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "Apple登录失败");
                }
                return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "登录失败，请检查验证码或账号");
            }
            Map<String, Object> retMap = new HashMap<>(2);
            retMap.put("user", user);
            return ResultUtil.success(retMap);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.91 第三方账号绑定手机号并登录。
     * info: phone, unionid, captcha
     */
    @RequestMapping("/bindPhone.do")
    public Result bindPhone(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info);
        } catch (Exception e) {
            log.warn("[bindPhone] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String phone = StringUtil.trimToEmpty(MapUtils.getString(json, "phone"));
        String unionid = StringUtil.trimToEmpty(MapUtils.getString(json, "unionid"));
        String captcha = StringUtil.trimToEmpty(MapUtils.getString(json, "captcha"));
        if (StringUtil.isEmpty(phone)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "手机号为空");
        }
        if (!StringUtil.isPhone(phone)) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "手机号不合法");
        }
        if (StringUtil.isEmpty(unionid)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "unionid为空");
        }
        if (StringUtil.isEmpty(captcha)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "验证码为空");
        }
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        try {
            LoginUserDTO user = userService.bindPhoneAndLogin(phone, unionid, captcha,
                    userInfo != null ? userInfo.getClientFlag() : null);
            Map<String, Object> retMap = new HashMap<>(2);
            retMap.put("user", user);
            return ResultUtil.success(retMap);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.93 苹果第三方账号绑定手机号并登录。
     * info: phone, appleSub, captcha（验证码 type=34）
     */
    @RequestMapping("/bindPhoneByApple.do")
    public Result bindPhoneByApple(HttpServletRequest request, Map<String, Object> map, String info) {
        Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info);
        } catch (Exception e) {
            log.warn("[bindPhoneByApple] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
        String phone = StringUtil.trimToEmpty(MapUtils.getString(json, "phone"));
        String appleSub = StringUtil.trimToEmpty(MapUtils.getString(json, "appleSub"));
        String captcha = StringUtil.trimToEmpty(MapUtils.getString(json, "captcha"));
        if (StringUtil.isEmpty(phone)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "手机号为空");
        }
        if (!StringUtil.isPhone(phone)) {
            return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "手机号不合法");
        }
        if (StringUtil.isEmpty(appleSub)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "appleSub为空");
        }
        if (StringUtil.isEmpty(captcha)) {
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "验证码为空");
        }
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        try {
            LoginUserDTO user = userService.bindPhoneByAppleAndLogin(phone, appleSub, captcha,
                    userInfo != null ? userInfo.getClientFlag() : null);
            Map<String, Object> retMap = new HashMap<>(2);
            retMap.put("user", user);
            return ResultUtil.success(retMap);
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    /**
     * 3.7 获取用户标识。无业务参数，uid 从登录态获取。
     * 未登录允许调用，三个 flag 均返回 0。
     *
     * @return data.showAddBaseFlag、data.addFiveModelFlag、data.showExpertApplyFlag（均为 0/1）
     */
    @RequestMapping("/getFlags.do")
    public Result getFlags(HttpServletRequest request, Map<String, Object> map, String info) {
        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
        if (userInfo == null) {
            userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
        }
        if (userInfo == null || userInfo.getUid() == null) {
            UserFlagsDataDTO defaults = new UserFlagsDataDTO();
            defaults.setShowAddBaseFlag(0);
            defaults.setAddFiveModelFlag(0);
            defaults.setShowExpertApplyFlag(0);
            return ResultUtil.success(defaults);
        }
        try {
            return ResultUtil.success(userService.getUserFlags(userInfo.getUid()));
        } catch (BizException e) {
            return ResultUtil.error(e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
                    e.getMessage());
        }
    }

    @RequestMapping("/detail.do")
    public Result detail(HttpServletRequest request, Map<String, Object> map, String info) {
    	UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
		Integer uid = userInfo.getUid();
		Map<String, Object> retMap = new HashMap<>(2);
        retMap.put("user", userService.selectByUid(uid));
        return ResultUtil.success(retMap);
    }
    
    @RequestMapping("/logout.do")
    public Result logout(HttpServletRequest request, Map<String, Object> map, String info) {
    	UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
		Integer uid = userInfo.getUid();
		String requestToken = LoginTokenHeaderResolver.resolve(request);
		if (requestToken == null && userInfo.getLoginToken() != null) {
			requestToken = userInfo.getLoginToken();
		}
		loginTokenValidator.logoutSession(uid, requestToken);
		imAccessTokenCacheService.invalidate(uid);
		return ResultUtil.success();
    }
    
    @RequestMapping("/cancel.do")
    public Result cancel(HttpServletRequest request, Map<String, Object> map, String info) {
    	UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
		Integer uid = userInfo.getUid();
		LoginUserDTO user = userService.selectByUid(uid);
		if (user == null) {
			return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "用户信息不存在或已禁用或已注销");
		}
		Map<String, Object> cancelMap=new HashMap<>();
		cancelMap.put("phone", user.getPhone());
		cancelMap.put("uid", uid);
		userService.cancelUser(cancelMap);
		// 清空用户缓存
		String userLoginKey=RedisKeyConstants.creatKey("loginKey_",uid+"");
		Object tokenKey=redisUtils.get(userLoginKey);
		if(!StringUtil.isNullOrEmpty(userLoginKey)){
			redisUtils.delete(userLoginKey);
		}
		if(!StringUtil.isNullOrEmpty(tokenKey)){
			redisUtils.delete(""+tokenKey);
		}
		imAccessTokenCacheService.invalidate(uid);
		return ResultUtil.success();
    }
    
	@RequestMapping("/getJumpUrl.do")
	public Object getJumpUrl(HttpServletRequest request, Map<String, Object> map, String info){
		UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
		if (userInfo == null) {
			userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
		}
		if (userInfo == null || userInfo.getUid() == null) {
			return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
		}
		Map<String, Object> json;
        try {
            json = JSONUtils.json2Map(info);
        } catch (Exception e) {
            log.warn("[getJumpUrl] info 解析失败: {}", e.getMessage());
            return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "info 非合法 JSON");
        }
		//1 代表跳转写作助理页面2代表跳转专家对话页面 3代表跳转思维训练页面 4引导页思维训练页面
		Integer type = MapUtils.getInteger(json, "type",1);
		Integer uid = userInfo.getUid();
		LoginUserDTO userDTO=userService.selectByUid(uid);
		if (userDTO == null) {
			return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "用户信息不存在");
		}
		Integer agentId = null;
		if (type == 2) {
			agentId = MapUtils.getInteger(json, "agentId");
			if (agentId == null) {
				return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "agentId不能为空");
			}
		} else if (type == 1||type == 3||type == 4) {
			agentId = userAgentDao.selectIdByUid(uid);
			if (agentId == null) {
				return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "用户专家信息不存在");
			}
		}

		JumpLoginTokenResult tokenResult = resolveJumpLoginToken(userInfo, userDTO, uid);
		log.info("[getJumpUrl] uid={} type={} tokenMode={}", uid, type, tokenResult.mode);

		String redirectSuffix = "%2Fpages%2Fchat%2Fchat%3FagentId%3D" + agentId;
		Map<String, Object> retMap = new HashMap<>();
		if(type==1){
			retMap.put("jumpUrl", buildJumpUrl(LoadSysProperties.get("zhzlUrl"), tokenResult.token, redirectSuffix));
		}else if(type==2){
			retMap.put("jumpUrl", buildJumpUrl(LoadSysProperties.get("aiChatUrl"), tokenResult.token, redirectSuffix));
		}else if(type==3){
			retMap.put("jumpUrl", buildJumpUrl(LoadSysProperties.get("swChatUrl"), tokenResult.token,
					redirectSuffix + "%26type%3D2"));
		}else if(type==4){
			retMap.put("jumpUrl", buildJumpUrl(LoadSysProperties.get("ydswChatUrl"), tokenResult.token,
					redirectSuffix + "%26type%3D2%26fromGuideFlag%3Dtrue"));
		}
		retMap.put("loginToken", tokenResult.token);
		retMap.put("tokenMode", tokenResult.mode);
		return ResultUtil.success(retMap);
	}

	private static String buildJumpUrl(String baseUrl, String loginToken, String redirectEncoded) {
		return baseUrl + "&loginToken=" + loginToken + "&redirect=" + redirectEncoded;
	}

	/**
	 * 新 App（Header xLoginToken 已由 Filter 校验）：透传 App loginToken；
	 * 老 App 无 Header：生成 at5dexpert 临时 token（不影响线上）。
	 */
	private JumpLoginTokenResult resolveJumpLoginToken(UserInfo userInfo, LoginUserDTO userDTO, Integer uid) {
		if (userInfo != null && !StringUtil.isEmpty(userInfo.getLoginToken())) {
			return new JumpLoginTokenResult(userInfo.getLoginToken().trim(), "app_session");
		}
		int expireSeconds = 300;
		String tempLoginTokenCacheTime = LoadSysProperties.get("tempLoginTokenCacheTime");
		if (!StringUtil.isNullOrEmpty(tempLoginTokenCacheTime)) {
			try {
				expireSeconds = Integer.parseInt(tempLoginTokenCacheTime);
			} catch (Exception e) {
				expireSeconds = 300;
			}
		}
		if (expireSeconds > 3600) {
		 expireSeconds = 3600;
		}
		String tempLoginToken = "at5dexpert_" + StringUtil.createHxAccount();
		redisUtils.set(tempLoginToken, userDTO.getPhone(), Duration.ofSeconds(expireSeconds));
		log.info("[getJumpUrl] 生成临时 loginToken uid={} expireSeconds={}", uid, expireSeconds);
		return new JumpLoginTokenResult(tempLoginToken, "temp_expert");
	}

	private static final class JumpLoginTokenResult {
		private final String token;
		private final String mode;

		private JumpLoginTokenResult(String token, String mode) {
			this.token = token;
			this.mode = mode;
		}
	}

}
