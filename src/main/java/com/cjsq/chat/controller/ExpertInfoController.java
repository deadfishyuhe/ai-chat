package com.cjsq.chat.controller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cjsq.chat.commons.exception.BizException;
import com.cjsq.chat.commons.exception.ExceptionConst;
import com.cjsq.chat.commons.utils.StringUtil;
import com.cjsq.chat.dto.CategoryWithTagsDTO;
import com.cjsq.chat.dto.TagDTO;
import com.cjsq.chat.filter.UnifiedRequestFilter;
import com.cjsq.chat.message.Result;
import com.cjsq.chat.message.ResultUtil;
import com.cjsq.chat.model.ExpertInfo;
import com.cjsq.chat.service.ExpertInfoService;
import com.cjsq.chat.support.UserInfo;
import com.cjsq.chat.util.JSONUtils;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/app/expert")
public class ExpertInfoController {
	@Autowired
	private ExpertInfoService expertInfoService;
	/**
	 * 查询所有分类及每个分类关联的标签。
	 * 律师分类的 tagId 为三级标签（t_expert_sub_tag.sub_tag_id），保存时仍传 tagIds。
	 */
	@RequestMapping("/categoryWithTags.do")
	public Result addText(HttpServletRequest request, Map<String, Object> map, String info) {
		UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
		if (userInfo == null) {
			userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
		}
		if (userInfo == null || userInfo.getUid() == null) {
			return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
		}
		List<CategoryWithTagsDTO> categoryList = expertInfoService.selectAllCategoryWithTags();
		Map<String, Object> retMap = new HashMap<String, Object>();
		retMap.put("list", categoryList);
		return ResultUtil.success(retMap);
	}

	/**
	 * 3.97 律师分类下的标签列表。info 无参；data.list 为 tagId、tagName。
	 * 首条固定 tagId=-1、tagName=全部。未配置 lawyerCategoryId 或无标签时仍返回该条。支持游客。
	 */
	@RequestMapping("/lawyerCategoryWithTags.do")
	public Result lawyerCategoryWithTags(HttpServletRequest request, Map<String, Object> map, String info) {
		List<TagDTO> tagList = expertInfoService.selectLawyerCategoryTags();
		Map<String, Object> retMap = new HashMap<String, Object>();
		retMap.put("list", tagList);
		return ResultUtil.success(retMap);
	}
	
	@RequestMapping("/submitFlag.do")
	public Result submitFlag(HttpServletRequest request, Map<String, Object> map, String info) {
		UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
		if (userInfo == null) {
			userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
		}
		if (userInfo == null || userInfo.getUid() == null) {
			return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
		}
		Map<String, Object> retMap = new HashMap<String, Object>();
		retMap.put("flag", expertInfoService.selectSubmitFlag(userInfo.getUid()));
		return ResultUtil.success(retMap);
	}
	
	@RequestMapping("/submit.do")
	public Object submitExpertInfo(HttpServletRequest request, Map<String, Object> map, String info) throws IOException {
		UserInfo userInfo = (UserInfo) MapUtils.getObject(map, "_user");
		if (userInfo == null) {
			userInfo = (UserInfo) request.getAttribute(UnifiedRequestFilter.ATTR_USER);
		}
		if (userInfo == null || userInfo.getUid() == null) {
			return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "请先登录");
		}
		Map<String, Object> json = JSONUtils.json2Map(info);
		
		// 获取用户ID
		Integer uid = userInfo.getUid();
		// 专家分类ID（必填）
		Integer categoryId = MapUtils.getInteger(json, "categoryId");
		if (StringUtil.isNullOrEmpty(categoryId) || categoryId <= 0) {
			return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "专家分类ID不能为空");
		}
		
		// 姓名（必填）
		String name = MapUtils.getString(json, "name");
		if (StringUtil.isNullOrEmpty(name)) {
			return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "姓名不能为空");
		}
		
		// 身份证号（必填）
		String idNumber = MapUtils.getString(json, "idNumber");
		if (StringUtil.isNullOrEmpty(idNumber)) {
			return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "身份证号不能为空");
		}
		
		// 联系电话（必填）
		String phoneNumber = MapUtils.getString(json, "phoneNumber");
		if (StringUtil.isNullOrEmpty(phoneNumber)) {
			return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "联系电话不能为空");
		}
		if (!StringUtil.isPhone(phoneNumber)) {
			return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "手机号不合法");
		}
		
		// 个人简介（必填）
		String profile = MapUtils.getString(json, "profile");
		if (StringUtil.isNullOrEmpty(profile)) {
			return ResultUtil.error(ExceptionConst.BIZ_PARAM_IS_EMPTY, "个人简介不能为空");
		}
		
		// 标签ID列表（可选）
		List<Integer> tagIds = null;
		Object tagIdsObj = json.get("tagIds");
		if (tagIdsObj != null) {
			if (tagIdsObj instanceof List) {
				@SuppressWarnings("unchecked")
				List<Object> tagIdsList = (List<Object>) tagIdsObj;
				tagIds = new ArrayList<Integer>();
				for (Object tagIdObj : tagIdsList) {
					if (tagIdObj instanceof Integer) {
						tagIds.add((Integer) tagIdObj);
					} else if (tagIdObj instanceof Number) {
						tagIds.add(((Number) tagIdObj).intValue());
					}
				}
			}
		}
		
		// 构建专家信息对象
		ExpertInfo expertInfo = new ExpertInfo();
		expertInfo.setUid(uid);
		expertInfo.setCategoryId(categoryId);
		expertInfo.setName(name);
		expertInfo.setIdNumber(idNumber);
		expertInfo.setPhoneNumber(phoneNumber);
		expertInfo.setProfile(profile);
		// 调用Service提交专家入驻申请
		try {
			Integer expertId = expertInfoService.submitExpertInfo(expertInfo, tagIds);
			Map<String, Object> retMap = new HashMap<String, Object>();
			retMap.put("expertId", expertId);
			return ResultUtil.success(retMap);
		} catch (BizException e) {
			return ResultUtil.error(
					e.getErrorCode() != null ? e.getErrorCode() : ExceptionConst.BIZ_COMMON_ERROR,
					e.getMessage());
		} catch (RuntimeException e) {
			// 如果是重复提交的错误，直接返回错误信息
			if (e.getMessage() != null && e.getMessage().contains("已经提交过")) {
				return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, e.getMessage());
			}
			return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "提交专家入驻申请失败：" + e.getMessage());
		} catch (Exception e) {
			return ResultUtil.error(ExceptionConst.BIZ_COMMON_ERROR, "提交专家入驻申请失败：" + e.getMessage());
		}
	}
	
}
