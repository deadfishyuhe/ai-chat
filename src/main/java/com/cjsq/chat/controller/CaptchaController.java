package com.cjsq.chat.controller;

import java.io.IOException;
import java.text.MessageFormat;
import java.util.Date;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.utils.DateUtil;
import com.cjsq.chat.commons.utils.RandomNumberUtils;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.constant.MessageSmsConst;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.model.Captcha;
import com.cjsq.chat.model.ServiceResult;
import com.cjsq.chat.service.CaptchaService;
import com.cjsq.chat.service.CommonService;
import com.cjsq.chat.service.UserService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;
import com.cjsq.chat.utils.LoadSysProperties;
import com.cjsq.chat.utils.SendSmsUtil;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping(value = "/app/captcha")
public class CaptchaController {
	private static final Logger log = LoggerFactory.getLogger(CaptchaController.class);
	@Autowired
	private CaptchaService captchaService;
	@Autowired
	private CommonService commonService;
	@Autowired
	private UserService userService;

	@RequestMapping("/create.do")
		public Result create(HttpServletRequest request,Map<String, Object> map, String info) throws IOException {
			Map<String, Object> json = JSONUtils.json2Map(info);
			String phone = MapUtils.getString(json,"phone");
			Integer type = MapUtils.getInteger(json,"type");
			if (StringUtil.isNullOrEmpty(phone)) {
				return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "phone为空");
			}
			if(!StringUtil.isPhone(phone)){
				return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "手机号不合法");
			}
			if (StringUtil.isNullOrEmpty(type)) {
				return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "type为空");
			}
			//1校验验证码0不校验
			String checkCaptchaFlag="1";
			String dbCheckCaptchaFlag=LoadSysProperties.get("checkCaptchaFlag");
			if(!StringUtil.isNullOrEmpty(dbCheckCaptchaFlag)){
				checkCaptchaFlag=dbCheckCaptchaFlag;
			}
			if(checkCaptchaFlag.equals("0")){
				return ResultUtil.success("发送验证码成功");
			}
			// 校验发送验证码规则信息
			String code = RandomNumberUtils.createNum(4);
			Captcha captcha = new Captcha();
			captcha.setPhone(phone);
			captcha.setCode(code);
			captcha.setType(type);
			UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
			String ip=userInfo.getIp();
			if(captchaService.selectIsWhitePhone(phone)==0){
				//String key =RedisKeyConstants.creatKey("captcha_",userInfo.getImei()+"_"+ip);
//				String key = RedisKeyConstants.creatKey("captcha_","_"+ip);
//				if(!redisUtils.exists(key)){
//					log.error("sendcaptchaerror");
//					Map<String, Object> param=new HashMap<>();
//					param.put("phone", phone);
//					param.put("ip", ip);
//					captchaService.insertBlackPhone(param);
//					return ResultUtil.success("发送验证码成功");
//				}
			}
			captcha.setIp(ip);
			ServiceResult serviceResult=captchaService.checkCaptchaRule(captcha);
			if(serviceResult==null){
				return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "发送验证码失败");
			}
			String retCode=serviceResult.getCode();
			if(retCode.equals("-1999")||retCode.equals("-999")||retCode.equals("-888")||retCode.equals("-777")){
				log.error("sendcaptchaerror{} {}",retCode,serviceResult.getMsg());
				return ResultUtil.success("发送验证码成功");
			}
			if(retCode.equals("0")){
				captcha.setSendTime(new Date());
				Date expireTime = DateUtil.add_minute(captcha.getSendTime(),Integer.valueOf(10));
				captcha.setExpireTime(expireTime);
				//先保存验证码默认状态发送成功
				int i=captchaService.insertCaptcha(captcha);
				if(i==1){
					String content = LoadSysProperties.get(MessageSmsConst.CHECKCODESMS);// 获取短信模板您的验证码是：{0}。请不要把验证码泄露给其他人。
					content = MessageFormat.format(content, new Object[] { code });
					Map<String, String> smsMap=commonService.getUserSmsApiInfo();
					content="【"+smsMap.get("sign")+"】"+content;
					if (SendSmsUtil.sendSms(phone, content,smsMap)){
						return ResultUtil.success("发送验证码成功");
					}else {
						// 如果短信平台发送失败修改状态为发送失败
						captchaService.updateSendFlag(captcha);
						return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "发送验证码失败");
					}
				}else{
					return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "发送验证码失败");
				}
			}else{
				return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, serviceResult.getMsg());
			}
		}
}
