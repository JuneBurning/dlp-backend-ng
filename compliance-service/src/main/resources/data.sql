-- 合规报表模板种子数据（t-default 租户；可重入）
INSERT INTO compliance_report_templates (id, tenant_id, name, description, category, applicable_regulations, formats, estimated_pages, last_generated_at, created_at, updated_at)
SELECT 'tpl-gdpr-audit', 't-default', 'GDPR 数据合规审计报告', '按 GDPR 条款审计个人数据处理活动', 'compliance',
       '["GDPR Article 30","GDPR Article 35"]', '["PDF","DOCX"]', 42,
       NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM compliance_report_templates WHERE id = 'tpl-gdpr-audit');

INSERT INTO compliance_report_templates (id, tenant_id, name, description, category, applicable_regulations, formats, estimated_pages, last_generated_at, created_at, updated_at)
SELECT 'tpl-iso27001', 't-default', 'ISO 27001 安全态势月报', 'ISO 27001 控制目标达成度月度报表', 'operational',
       '["ISO 27001 A.5","ISO 27001 A.8"]', '["PDF","XLSX"]', 28,
       NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM compliance_report_templates WHERE id = 'tpl-iso27001');

INSERT INTO compliance_report_templates (id, tenant_id, name, description, category, applicable_regulations, formats, estimated_pages, last_generated_at, created_at, updated_at)
SELECT 'tpl-exec-summary', 't-default', '管理层安全运营摘要', '面向高管的安全运营 KPI 摘要', 'executive',
       '[]', '["PDF","HTML"]', 8,
       NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM compliance_report_templates WHERE id = 'tpl-exec-summary');

INSERT INTO compliance_report_templates (id, tenant_id, name, description, category, applicable_regulations, formats, estimated_pages, last_generated_at, created_at, updated_at)
SELECT 'tpl-audit-trail', 't-default', '审计轨迹取证报告', '审计六通道事件取证与导出', 'audit',
       '["SOX","ISO 27001 A.12"]', '["PDF","XLSX","HTML"]', 56,
       NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM compliance_report_templates WHERE id = 'tpl-audit-trail');
