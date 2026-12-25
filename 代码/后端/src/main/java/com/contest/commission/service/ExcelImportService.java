package com.contest.commission.service;

import com.contest.commission.config.AuthContext;
import com.opencsv.CSVReader;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.*;

/**
 * 目标 / 完成值 Excel(CSV) 拖入解析与预览校验：
 * 自动识别表头 → 字段映射 → 逐行校验（空值/非法数值/非法期间/目标为0/越权单位）→ 返回预览。
 */
@Service
public class ExcelImportService {

    private static final List<String> ORG_KEYS = List.of("分公司", "乡镇", "单位", "org_name", "org", "名称");
    private static final List<String> VAL_KEYS = List.of("目标值", "完成值", "目标", "完成", "数值", "金额", "value", "amount");
    private static final List<String> PERIOD_KEYS = List.of("期间", "月份", "考核期间", "period", "month");

    public Map<String, Object> preview(MultipartFile file, String importType, String defaultPeriod,
                                       String loginOrg, String loginRole) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("文件不存在或为空，请重新选择");
        }
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = filename.toLowerCase().endsWith(".csv") ? ".csv"
                : filename.toLowerCase().endsWith(".xls") ? ".xls"
                : filename.toLowerCase().endsWith(".xlsx") ? ".xlsx" : "";
        if (ext.isEmpty()) {
            throw new IllegalArgumentException("仅支持 .xlsx / .xls / .csv 文件");
        }
        List<List<String>> table = ext.equals(".csv") ? readCsv(file) : readExcel(file, ext);
        if (table.size() < 2) {
            throw new IllegalArgumentException("文件没有有效数据行");
        }
        List<String> header = table.get(0);
        int orgIdx = findColumn(header, ORG_KEYS);
        int valIdx = findColumn(header, VAL_KEYS);
        int periodIdx = findColumn(header, PERIOD_KEYS);
        if (orgIdx < 0 || valIdx < 0) {
            throw new IllegalArgumentException("表头识别失败：需要「分公司/乡镇」列与「目标值/完成值」列，实际表头为 " + header);
        }
        String period = (defaultPeriod == null || defaultPeriod.isBlank())
                ? YearMonth.now().toString() : defaultPeriod.trim();
        validatePeriod(period);

        List<Map<String, Object>> rows = new ArrayList<>();
        int errorCount = 0;
        for (int i = 1; i < table.size(); i++) {
            List<String> line = table.get(i);
            String org = cell(line, orgIdx);
            String rawVal = cell(line, valIdx);
            String rowPeriod = periodIdx >= 0 ? cell(line, periodIdx) : "";
            if (org.isEmpty() && rawVal.isEmpty()) continue; // 忽略空行
            List<String> errors = new ArrayList<>();
            if (org.isEmpty()) errors.add("分公司为空");
            if (rowPeriod.isEmpty()) rowPeriod = period;
            try {
                validatePeriod(rowPeriod);
            } catch (IllegalArgumentException e) {
                errors.add("非法期间：" + rowPeriod);
            }
            BigDecimal value = null;
            if (rawVal.isEmpty()) {
                errors.add("数值为空");
            } else {
                try {
                    value = new BigDecimal(rawVal.replace(",", "").trim());
                    if (value.compareTo(BigDecimal.ZERO) < 0) errors.add("数值不能为负");
                    if ("TARGET".equalsIgnoreCase(importType) && value.compareTo(BigDecimal.ZERO) == 0) {
                        errors.add("目标值不能为 0");
                    }
                } catch (NumberFormatException e) {
                    errors.add("非法数值：" + rawVal);
                }
            }
            // 分公司用户只能导入本单位目标，越权行直接标记错误
            if (AuthContext.ROLE_BRANCH.equals(loginRole) && loginOrg != null
                    && !loginOrg.equals(org)) {
                errors.add("越权：分公司用户只能导入本单位(" + loginOrg + ")目标");
            }
            if (!errors.isEmpty()) errorCount++;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("rowNo", i + 1);
            m.put("orgName", org);
            m.put("period", rowPeriod);
            m.put("value", value);
            m.put("errors", errors);
            rows.add(m);
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("解析后没有有效数据行");
        }
        Map<String, Object> mapping = new LinkedHashMap<>();
        mapping.put("分公司/乡镇", header.get(orgIdx));
        mapping.put("目标值/完成值", header.get(valIdx));
        if (periodIdx >= 0) mapping.put("期间", header.get(periodIdx));
        else mapping.put("期间", "未找到，采用默认期间 " + period);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("fileName", filename);
        result.put("importType", importType);
        result.put("defaultPeriod", period);
        result.put("headerMapping", mapping);
        result.put("rows", rows);
        result.put("totalRows", rows.size());
        result.put("errorRows", errorCount);
        return result;
    }

    private void validatePeriod(String period) {
        if (!period.matches("\\d{4}-(0[1-9]|1[0-2])")) {
            throw new IllegalArgumentException("非法期间格式：" + period + "（应为 yyyy-MM）");
        }
    }

    private int findColumn(List<String> header, List<String> keys) {
        for (String k : keys) {
            for (int i = 0; i < header.size(); i++) {
                String h = header.get(i).trim().toLowerCase();
                if (h.equals(k.toLowerCase())) return i;
            }
        }
        for (String k : keys) {
            for (int i = 0; i < header.size(); i++) {
                if (header.get(i).toLowerCase().contains(k.toLowerCase())) return i;
            }
        }
        return -1;
    }

    private String cell(List<String> line, int idx) {
        return idx < line.size() ? line.get(idx).replace("\t", "").trim() : "";
    }

    private List<List<String>> readExcel(MultipartFile file, String ext) {
        try (InputStream in = file.getInputStream();
             Workbook wb = ext.equals(".xlsx") ? new XSSFWorkbook(in) : new HSSFWorkbook(in)) {
            Sheet sheet = wb.getSheetAt(0);
            List<List<String>> table = new ArrayList<>();
            DataFormatter fmt = new DataFormatter();
            for (Row row : sheet) {
                if (row.getLastCellNum() <= 0) continue;
                List<String> line = new ArrayList<>();
                for (int c = 0; c < row.getLastCellNum(); c++) {
                    line.add(fmt.formatCellValue(row.getCell(c)).trim());
                }
                table.add(line);
            }
            return table;
        } catch (Exception e) {
            throw new IllegalArgumentException("Excel 格式错误或无法解析：" + e.getMessage());
        }
    }

    private List<List<String>> readCsv(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            byte[] bytes = in.readAllBytes();
            String text;
            try {
                text = new String(bytes, StandardCharsets.UTF_8);
                if (text.contains("\uFFFD")) text = new String(bytes, "GBK");
            } catch (Exception e) {
                text = new String(bytes, "GBK");
            }
            List<List<String>> table = new ArrayList<>();
            try (CSVReader reader = new CSVReader(new BufferedReader(new java.io.StringReader(text)))) {
                String[] line;
                while ((line = reader.readNext()) != null) {
                    table.add(Arrays.asList(line));
                }
            }
            return table;
        } catch (Exception e) {
            throw new IllegalArgumentException("CSV 格式错误或无法解析：" + e.getMessage());
        }
    }
}
