package com.contest.commission.controller;

import com.contest.commission.common.ApiResult;
import com.contest.commission.config.AuthContext;
import com.contest.commission.service.AuthService;
import com.contest.commission.service.CommissionService;
import com.contest.commission.service.ExcelImportService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 业务数据接口：基础数据、目标、完成值、拖入解析、计提结果、批次 */
@RestController
@RequestMapping("/api/data")
public class DataController {

    private final CommissionService service;
    private final ExcelImportService excelImport;
    private final AuthService authService;

    public DataController(CommissionService service, ExcelImportService excelImport, AuthService authService) {
        this.service = service;
        this.excelImport = excelImport;
        this.authService = authService;
    }

    @GetMapping("/bases")
    public Map<String, Object> bases() {
        return ApiResult.ok(service.bases());
    }

    @PostMapping("/bases")
    public Map<String, Object> addBase(@RequestBody Map<String, String> body) {
        service.addBase(body.get("orgCode"), body.get("orgName"), body.get("managerName"));
        return ApiResult.ok(null, "已新增基础数据");
    }

    @GetMapping("/targets")
    public Map<String, Object> targets(@RequestParam(required = false) String period,
                                       @RequestParam(required = false) String org) {
        return ApiResult.ok(service.targets(period, org));
    }

    @PostMapping("/targets")
    public Map<String, Object> saveTarget(@RequestBody Map<String, Object> body) {
        service.saveTarget(str(body.get("period")), str(body.get("orgName")),
                body.get("targetValue") == null ? null : new BigDecimal(String.valueOf(body.get("targetValue"))));
        return ApiResult.ok(null, "目标已保存并自动重算");
    }

    @GetMapping("/actuals")
    public Map<String, Object> actuals(@RequestParam(required = false) String period) {
        return ApiResult.ok(service.actuals(period));
    }

    @PostMapping("/actuals")
    public Map<String, Object> saveActual(@RequestBody Map<String, Object> body) {
        service.saveActual(str(body.get("period")), str(body.get("orgName")),
                body.get("actualValue") == null ? null : new BigDecimal(String.valueOf(body.get("actualValue"))));
        return ApiResult.ok(null, "完成值已保存并自动重算");
    }

    /** 拖入解析与预览校验 */
    @PostMapping("/import/preview")
    public Map<String, Object> preview(@RequestParam("file") MultipartFile file,
                                       @RequestParam("importType") String importType,
                                       @RequestParam(value = "period", required = false) String period) {
        AuthContext.User u = AuthContext.current();
        return ApiResult.ok(excelImport.preview(file, importType, period, u.orgName, u.role), "解析完成");
    }

    /** 确认预览并入库，自动触发测算 */
    @PostMapping("/import/confirm")
    @SuppressWarnings("unchecked")
    public Map<String, Object> confirm(@RequestBody Map<String, Object> body) {
        return ApiResult.ok(service.confirmImport(
                str(body.get("importType")), str(body.get("fileName")), str(body.get("defaultPeriod")),
                (List<Map<String, Object>>) body.get("rows")), "导入并测算完成");
    }

    @GetMapping("/results")
    public Map<String, Object> results(@RequestParam(required = false) String period,
                                       @RequestParam(required = false) String org) {
        return ApiResult.ok(service.results(period, org));
    }

    @PostMapping("/recalculate")
    public Map<String, Object> recalculate(@RequestBody Map<String, String> body) {
        String period = str(body.get("period"));
        if (period.isBlank()) throw new IllegalArgumentException("期间不能为空");
        int n = service.recalculate(period);
        authService.log(AuthContext.current().username, "RECALCULATE", period, "重算 " + n + " 条计提结果", "SUCCESS");
        return ApiResult.ok(Map.of("recalculated", n), "重算完成，规则变更已生效");
    }

    @GetMapping("/batches")
    public Map<String, Object> batches() {
        return ApiResult.ok(service.batches());
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}
