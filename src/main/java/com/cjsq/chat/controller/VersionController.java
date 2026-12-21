package com.cjsq.chat.controller;

import java.util.HashMap;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.service.ConfigService;
import com.cjsq.chat.support.UserInfo;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping(value = "/app/version")
public class VersionController {
	@Autowired
	private ConfigService sysConfigService;

	
	 @RequestMapping("/getVersion.do")
	    public Result getVersion(HttpServletRequest request, Map<String, Object> map, String info) {
	        UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
	        
	        String clientFlag =userInfo.getClientFlag();
			String appVersion=userInfo.getAppVersion();
			Map<String, Object> param=new HashMap<>(3);
			Integer clientType=null;
			//“01”微信小程序，“02”wap商城，“03”安卓，“04”IOS
			if(clientFlag.equals("03")){
				clientType=0;
			}else if(clientFlag.equals("04")){
				clientType=1;
			}else{
				return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "非app不能获取版本信息");
			}
			param.put("clientType", clientType);
			param.put("appVersion", appVersion);
			Map<String, Object> retMap=new HashMap<>(2);
			retMap.put("version", sysConfigService.selectVersion(param));
			return ResultUtil.success(retMap);
	    }
	
}
