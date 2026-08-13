-- dlp-center seed 数据（幂等：INSERT ... SELECT ... WHERE NOT EXISTS，兼容 PostgreSQL 与 H2；tenant_id='t-default'）

-- 策略中心：8 条代表策略（后端形态字段，对齐 policies.ts 的 toBackendPolicy 输出）
INSERT INTO dlp_policies (id, tenant_id, policy_name, description, policy_type, policy_mode, data_category, action, actions, conditions, scope, priority, status, enabled, trigger_count, current_version, created_at, updated_at)
SELECT 'p-001','t-default','财务数据外发防护','防止财务数据通过网络、邮件、IM等渠道外发','data_security','block','财务数据','block_alert','{"action":"block","severity":"critical","userMessage":"财务数据外发已阻断"}','{"channels":["email","im","network"],"actionTypes":["email.send","im.file_send","network.upload"],"classificationIn":["financial_report"],"minConfidence":0.8}','{"departments":["财务部","审计部"],"userCount":86}',100,1,TRUE,847,3,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_policies WHERE id = 'p-001');
INSERT INTO dlp_policies (id, tenant_id, policy_name, description, policy_type, policy_mode, data_category, action, actions, conditions, scope, priority, status, enabled, trigger_count, current_version, created_at, updated_at)
SELECT 'p-002','t-default','源代码保护策略','防止源代码上传至公共代码仓库或通过外部渠道泄露','data_security','approval','源代码','block_alert','{"action":"require_approval","severity":"critical","userMessage":"源代码外发需审批"}','{"channels":["browser","network"],"actionTypes":["browser.upload","network.upload"],"classificationIn":["source_code","secret_key"],"minConfidence":0.85}','{"departments":["研发部"],"userCount":120}',95,1,TRUE,234,2,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_policies WHERE id = 'p-002');
INSERT INTO dlp_policies (id, tenant_id, policy_name, description, policy_type, policy_mode, data_category, action, actions, conditions, scope, priority, status, enabled, trigger_count, current_version, created_at, updated_at)
SELECT 'p-003','t-default','个人信息保护 (PII)','检测并保护个人身份信息，包括身份证号、银行卡号、手机号等','data_security','alert','PII数据','alert_encrypt','{"action":"encrypt_before_write","severity":"high","userMessage":"检测到个人信息已加密"}','{"channels":["email","im","browser","network"],"actionTypes":["email.send","im.file_send","browser.upload"],"classificationIn":["pii"],"minConfidence":0.8}','{"departments":["全部"],"userCount":450}',90,1,TRUE,1284,1,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_policies WHERE id = 'p-003');
INSERT INTO dlp_policies (id, tenant_id, policy_name, description, policy_type, policy_mode, data_category, action, actions, conditions, scope, priority, status, enabled, trigger_count, current_version, created_at, updated_at)
SELECT 'p-004','t-default','屏幕水印策略','在敏感应用界面显示用户信息水印，防止截屏泄密','data_security','monitor','全部分类','audit_only','{"action":"audit_only","severity":"medium","userMessage":"屏幕水印已启用"}','{"channels":["screen"],"actionTypes":["screen.capture"],"minConfidence":0.5}','{"departments":["研发部","财务部","法务部"],"userCount":200}',80,1,TRUE,0,1,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_policies WHERE id = 'p-004');
INSERT INTO dlp_policies (id, tenant_id, policy_name, description, policy_type, policy_mode, data_category, action, actions, conditions, scope, priority, status, enabled, trigger_count, current_version, created_at, updated_at)
SELECT 'p-005','t-default','进程行为监控','监控高风险进程行为，包括命令行注入、提权操作等','behavior_audit','alert','进程行为','audit_alert','{"action":"warn","severity":"high","userMessage":"高风险进程行为已记录"}','{"channels":["device"],"actionTypes":["process.exec"],"minConfidence":0.7}','{"departments":["全部"],"userCount":450}',85,1,TRUE,5621,2,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_policies WHERE id = 'p-005');
INSERT INTO dlp_policies (id, tenant_id, policy_name, description, policy_type, policy_mode, data_category, action, actions, conditions, scope, priority, status, enabled, trigger_count, current_version, created_at, updated_at)
SELECT 'p-006','t-default','USB存储设备控制','控制USB存储设备的使用，防止数据通过移动存储泄露','device_control','block','全部文件','block_alert','{"action":"block","severity":"high","userMessage":"USB写入已阻断"}','{"channels":["usb"],"actionTypes":["usb.write"],"minConfidence":0.6}','{"departments":["全部"],"userCount":450}',90,1,TRUE,89,1,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_policies WHERE id = 'p-006');
INSERT INTO dlp_policies (id, tenant_id, policy_name, description, policy_type, policy_mode, data_category, action, actions, conditions, scope, priority, status, enabled, trigger_count, current_version, created_at, updated_at)
SELECT 'p-007','t-default','软件黑名单策略','禁止运行未授权软件，包括远程控制、翻墙工具等','app_control','block','应用程序','block_alert','{"action":"block","severity":"critical","userMessage":"未授权软件已阻止运行"}','{"channels":["device"],"actionTypes":["process.exec"],"minConfidence":0.9}','{"departments":["全部"],"userCount":450}',95,1,TRUE,342,1,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_policies WHERE id = 'p-007');
INSERT INTO dlp_policies (id, tenant_id, policy_name, description, policy_type, policy_mode, data_category, action, actions, conditions, scope, priority, status, enabled, trigger_count, current_version, created_at, updated_at)
SELECT 'p-008','t-default','AI模型输入审计','审计发送给AI模型的敏感数据，防止数据通过AI渠道泄露','ai_security','alert','全部分类','audit_alert','{"action":"warn","severity":"critical","userMessage":"AI输入含敏感数据已记录"}','{"channels":["external_ai"],"actionTypes":["ai.prompt.submit"],"minConfidence":0.8}','{"departments":["全部"],"userCount":450}',95,0,FALSE,12847,1,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_policies WHERE id = 'p-008');

-- 策略版本（p-001 有 3 个版本）
INSERT INTO dlp_policy_versions (id, policy_id, tenant_id, version, change_log, snapshot, published_by, published_at, status)
SELECT 'pv-001-1','p-001','t-default',1,'初始版本','{"policyName":"财务数据外发防护","status":1}','admin','2026-02-01T08:00:00Z','archived'
WHERE NOT EXISTS (SELECT 1 FROM dlp_policy_versions WHERE id = 'pv-001-1');
INSERT INTO dlp_policy_versions (id, policy_id, tenant_id, version, change_log, snapshot, published_by, published_at, status)
SELECT 'pv-001-2','p-001','t-default',2,'扩大财务部覆盖范围','{"policyName":"财务数据外发防护","status":1}','admin','2026-02-20T08:00:00Z','archived'
WHERE NOT EXISTS (SELECT 1 FROM dlp_policy_versions WHERE id = 'pv-001-2');
INSERT INTO dlp_policy_versions (id, policy_id, tenant_id, version, change_log, snapshot, published_by, published_at, status)
SELECT 'pv-001-3','p-001','t-default',3,'提升阻断优先级至 critical','{"policyName":"财务数据外发防护","status":1}','admin','2026-03-10T08:00:00Z','active'
WHERE NOT EXISTS (SELECT 1 FROM dlp_policy_versions WHERE id = 'pv-001-3');

-- 部门树（getDepartmentTree 用）
INSERT INTO dlp_departments (id, tenant_id, name, parent_id, level, manager_id, manager_name, user_count, avg_risk_score, created_at)
SELECT 'd-root','t-default','集团总部',NULL,1,'u-admin','管理员',450,32,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_departments WHERE id = 'd-root');
INSERT INTO dlp_departments (id, tenant_id, name, parent_id, level, manager_id, manager_name, user_count, avg_risk_score, created_at)
SELECT 'd-rd','t-default','研发部','d-root',2,'u-mgr1','张研',120,45,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_departments WHERE id = 'd-rd');
INSERT INTO dlp_departments (id, tenant_id, name, parent_id, level, manager_id, manager_name, user_count, avg_risk_score, created_at)
SELECT 'd-fin','t-default','财务部','d-root',2,'u-mgr2','李财',86,28,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_departments WHERE id = 'd-fin');
INSERT INTO dlp_departments (id, tenant_id, name, parent_id, level, manager_id, manager_name, user_count, avg_risk_score, created_at)
SELECT 'd-hr','t-default','人力资源部','d-root',2,'u-mgr3','王人',24,22,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_departments WHERE id = 'd-hr');
INSERT INTO dlp_departments (id, tenant_id, name, parent_id, level, manager_id, manager_name, user_count, avg_risk_score, created_at)
SELECT 'd-legal','t-default','法务部','d-root',2,'u-mgr4','赵法',18,35,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_departments WHERE id = 'd-legal');
INSERT INTO dlp_departments (id, tenant_id, name, parent_id, level, manager_id, manager_name, user_count, avg_risk_score, created_at)
SELECT 'd-rd-fe','t-default','前端组','d-rd',3,'u-lead1','孙前',40,48,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_departments WHERE id = 'd-rd-fe');
INSERT INTO dlp_departments (id, tenant_id, name, parent_id, level, manager_id, manager_name, user_count, avg_risk_score, created_at)
SELECT 'd-rd-be','t-default','后端组','d-rd',3,'u-lead2','周后',80,42,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_departments WHERE id = 'd-rd-be');

-- 合规报表订阅（2 条）
INSERT INTO dlp_report_subscriptions (id, tenant_id, template_id, template_name, cron, cron_label, recipients, format, enabled, created_at, last_sent_at, next_send_at)
SELECT 'sub-1','t-default','tpl-1','财务数据保护月报','0 0 1 * *','每月1日 00:00','["compliance@corp","cfo@corp"]','PDF',TRUE,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_report_subscriptions WHERE id = 'sub-1');
INSERT INTO dlp_report_subscriptions (id, tenant_id, template_id, template_name, cron, cron_label, recipients, format, enabled, created_at, last_sent_at, next_send_at)
SELECT 'sub-2','t-default','tpl-3','PII 合规周报','0 0 * * 1','每周一 00:00','["compliance@corp"]','XLSX',TRUE,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_report_subscriptions WHERE id = 'sub-2');

-- 分类树（3 层）
INSERT INTO dlp_classification_categories (id, tenant_id, name, parent_id, level, color, label_count, created_at)
SELECT 'cat-root','t-default','数据分类',NULL,1,'#7c5cff',8,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_categories WHERE id = 'cat-root');
INSERT INTO dlp_classification_categories (id, tenant_id, name, parent_id, level, color, label_count, created_at)
SELECT 'cat-pii','t-default','个人信息','cat-root',2,'#ff7d71',3,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_categories WHERE id = 'cat-pii');
INSERT INTO dlp_classification_categories (id, tenant_id, name, parent_id, level, color, label_count, created_at)
SELECT 'cat-fin','t-default','财务数据','cat-root',2,'#ffb15e',2,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_categories WHERE id = 'cat-fin');
INSERT INTO dlp_classification_categories (id, tenant_id, name, parent_id, level, color, label_count, created_at)
SELECT 'cat-src','t-default','源代码与密钥','cat-root',2,'#6fd0a4',2,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_categories WHERE id = 'cat-src');
INSERT INTO dlp_classification_categories (id, tenant_id, name, parent_id, level, color, label_count, created_at)
SELECT 'cat-pii-id','t-default','身份证号','cat-pii',3,'#ff7d71',1,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_categories WHERE id = 'cat-pii-id');
INSERT INTO dlp_classification_categories (id, tenant_id, name, parent_id, level, color, label_count, created_at)
SELECT 'cat-pii-phone','t-default','手机号','cat-pii',3,'#ff7d71',1,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_categories WHERE id = 'cat-pii-phone');

-- 分类标签
INSERT INTO dlp_classification_labels (id, tenant_id, category_id, name, sensitivity, color, rule_ids, hit_count_30d, created_at)
SELECT 'lbl-1','t-default','cat-pii-id','身份证号(PII)','critical','#ff7d71','["dr-1"]',1284,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_labels WHERE id = 'lbl-1');
INSERT INTO dlp_classification_labels (id, tenant_id, category_id, name, sensitivity, color, rule_ids, hit_count_30d, created_at)
SELECT 'lbl-2','t-default','cat-pii-phone','手机号(PII)','high','#ffb15e','["dr-2"]',856,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_labels WHERE id = 'lbl-2');
INSERT INTO dlp_classification_labels (id, tenant_id, category_id, name, sensitivity, color, rule_ids, hit_count_30d, created_at)
SELECT 'lbl-3','t-default','cat-fin','财务报表','critical','#ff7d71','["dr-3"]',847,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_labels WHERE id = 'lbl-3');
INSERT INTO dlp_classification_labels (id, tenant_id, category_id, name, sensitivity, color, rule_ids, hit_count_30d, created_at)
SELECT 'lbl-4','t-default','cat-fin','预算数据','high','#ffb15e','[]',234,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_labels WHERE id = 'lbl-4');
INSERT INTO dlp_classification_labels (id, tenant_id, category_id, name, sensitivity, color, rule_ids, hit_count_30d, created_at)
SELECT 'lbl-5','t-default','cat-src','源代码','high','#6fd0a4','["dr-4"]',342,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_labels WHERE id = 'lbl-5');
INSERT INTO dlp_classification_labels (id, tenant_id, category_id, name, sensitivity, color, rule_ids, hit_count_30d, created_at)
SELECT 'lbl-6','t-default','cat-src','API 密钥','critical','#ff7d71','[]',38,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_classification_labels WHERE id = 'lbl-6');

-- 检测规则（8 条，含 contextRules/exclusionRules/scope/testStats/validators JSON）
INSERT INTO dlp_detection_rules (id, tenant_id, name, type, group_id, severity, enabled, pattern, description, confidence, context_rules, exclusion_rules, scope, test_stats, validators, hit_count, lifecycle, version, updated_by, created_at, updated_at)
SELECT 'dr-1','t-default','身份证号检测','regex','g-pii','critical',TRUE,'[1-9]\d{5}(18|19|20)\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])\d{3}[\dXx]','中国大陆身份证号正则匹配',0.95,'[{"distance":5,"keywords":["身份证"],"mode":"require","weight":1.0}]','[{"description":"测试数据排除","enabled":true,"pattern":"test_"}]','{"fileTypes":[".txt",".csv",".xlsx"],"dataSources":["file","email"]}','{"precision":0.95,"recall":0.92,"falsePositiveRate":0.05,"sampleCount":1000,"lastTestAt":"2026-03-01"}','{"caseSensitive":false,"checksum":["cn_id"],"entropy":false,"wholeWord":false}',1284,'published','1.0','admin',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_detection_rules WHERE id = 'dr-1');
INSERT INTO dlp_detection_rules (id, tenant_id, name, type, group_id, severity, enabled, pattern, description, confidence, context_rules, exclusion_rules, scope, test_stats, validators, hit_count, lifecycle, version, updated_by, created_at, updated_at)
SELECT 'dr-2','t-default','手机号检测','regex','g-pii','high',TRUE,'1[3-9]\d{9}','中国大陆手机号正则匹配',0.9,'[]','[]','{"fileTypes":[".txt",".csv"]}','{"precision":0.9,"recall":0.88,"falsePositiveRate":0.08,"sampleCount":800}',NULL,856,'published','1.0','admin',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_detection_rules WHERE id = 'dr-2');
INSERT INTO dlp_detection_rules (id, tenant_id, name, type, group_id, severity, enabled, pattern, description, confidence, context_rules, exclusion_rules, scope, test_stats, validators, hit_count, lifecycle, version, updated_by, created_at, updated_at)
SELECT 'dr-3','t-default','财务报表关键词','keyword','g-fin','critical',TRUE,'财务报表|年报|预算|薪酬','财务数据关键词检测',0.85,'[]','[]','{}','{"precision":0.85,"recall":0.9,"falsePositiveRate":0.12,"sampleCount":500}',NULL,847,'published','1.0','admin',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_detection_rules WHERE id = 'dr-3');
INSERT INTO dlp_detection_rules (id, tenant_id, name, type, group_id, severity, enabled, pattern, description, confidence, context_rules, exclusion_rules, scope, test_stats, validators, hit_count, lifecycle, version, updated_by, created_at, updated_at)
SELECT 'dr-4','t-default','源代码特征','keyword','g-src','high',TRUE,'import |package |public class ','源代码特征关键词',0.8,'[]','[]','{"fileTypes":[".java",".py",".js"]}','{"precision":0.8,"recall":0.82,"falsePositiveRate":0.15,"sampleCount":300}',NULL,342,'published','1.0','admin',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_detection_rules WHERE id = 'dr-4');
INSERT INTO dlp_detection_rules (id, tenant_id, name, type, group_id, severity, enabled, pattern, description, confidence, context_rules, exclusion_rules, scope, test_stats, validators, hit_count, lifecycle, version, updated_by, created_at, updated_at)
SELECT 'dr-5','t-default','银行卡号(Luhn)','identifier','g-fin','high',TRUE,'4[0-9]{12}(?:[0-9]{3})?','Visa 卡号 Luhn 校验',0.92,'[]','[]','{}','{"precision":0.92,"recall":0.85,"falsePositiveRate":0.04,"sampleCount":200}','{"caseSensitive":false,"checksum":["luhn"],"entropy":false,"wholeWord":false}',256,'published','1.0','admin',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_detection_rules WHERE id = 'dr-5');
INSERT INTO dlp_detection_rules (id, tenant_id, name, type, group_id, severity, enabled, pattern, description, confidence, context_rules, exclusion_rules, scope, test_stats, validators, hit_count, lifecycle, version, updated_by, created_at, updated_at)
SELECT 'dr-6','t-default','API 密钥模式','regex','g-src','critical',TRUE,'AKIA[0-9A-Z]{16}','AWS Access Key 模式',0.96,'[]','[]','{}','{"precision":0.96,"recall":0.9,"falsePositiveRate":0.02,"sampleCount":100}',NULL,38,'published','1.0','admin',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_detection_rules WHERE id = 'dr-6');
INSERT INTO dlp_detection_rules (id, tenant_id, name, type, group_id, severity, enabled, pattern, description, confidence, context_rules, exclusion_rules, scope, test_stats, validators, hit_count, lifecycle, version, updated_by, created_at, updated_at)
SELECT 'dr-7','t-default','邮箱地址','regex','g-pii','medium',FALSE,'[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}','邮箱地址正则',0.88,'[]','[]','{}','{"precision":0.88,"recall":0.95,"falsePositiveRate":0.1,"sampleCount":600}',NULL,412,'draft','0.9','admin',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_detection_rules WHERE id = 'dr-7');
INSERT INTO dlp_detection_rules (id, tenant_id, name, type, group_id, severity, enabled, pattern, description, confidence, context_rules, exclusion_rules, scope, test_stats, validators, hit_count, lifecycle, version, updated_by, created_at, updated_at)
SELECT 'dr-8','t-default','IP 地址','regex','g-net','low',TRUE,'((25[0-5]|2[0-4]\d|[01]?\d\d?)\.){3}(25[0-5]|2[0-4]\d|[01]?\d\d?)','IPv4 地址',0.82,'[]','[]','{}','{"precision":0.82,"recall":0.98,"falsePositiveRate":0.2,"sampleCount":400}',NULL,1820,'published','1.0','admin',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_detection_rules WHERE id = 'dr-8');

-- 应用管控策略（3 条种子）
INSERT INTO dlp_app_control_policies (id, tenant_id, app_name, action, endpoint, reason, risk_level, status, user_name, created_at)
SELECT 'acp-1','t-default','TeamViewer','block','host-fin-01','未授权远程控制软件','critical','active','u-alice',CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_app_control_policies WHERE id = 'acp-1');
INSERT INTO dlp_app_control_policies (id, tenant_id, app_name, action, endpoint, reason, risk_level, status, user_name, created_at)
SELECT 'acp-2','t-default','WeChat','monitor','host-rd-02','IM 软件监控','medium','active','u-bob',CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_app_control_policies WHERE id = 'acp-2');
INSERT INTO dlp_app_control_policies (id, tenant_id, app_name, action, endpoint, reason, risk_level, status, user_name, created_at)
SELECT 'acp-3','t-default','USBStorage','block','host-hr-01','禁止 USB 存储','high','active','u-carol',CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_app_control_policies WHERE id = 'acp-3');

-- 扫描规则包（3 条种子）
INSERT INTO dlp_scan_rule_packs (id, tenant_id, name, description, category, status, version, rules, approval, compatible_engines, data_sources, sensitivity_level, false_positive_strategy, last_test_result, logic_mode, published_version, rollout, trigger_actions, schedule, created_by, published_at, hit_count_7d, accuracy, created_at, updated_at)
SELECT 'rp-1','t-default','PII 全量检测包','覆盖身份证/手机/邮箱等个人信息的检测规则集合','data-type','published','1.2','[{"ruleId":"dr-1","ruleName":"身份证号检测","ruleType":"regex","priority":100,"enabled":true},{"ruleId":"dr-2","ruleName":"手机号检测","ruleType":"regex","priority":90,"enabled":true}]','{"required":true,"reviewer":"合规官","approvedBy":"admin","approvedAt":"2026-02-01T00:00:00Z"}','["engine-v1","engine-v2"]','["file","email","im"]','critical','关键词+正则+校验位','{"confidence":0.95,"falsePositiveRate":0.05,"passed":true,"testedAt":"2026-02-01"}','all','1.2','{"canaryPercent":100,"environment":"prod","rollbackVersion":"1.1"}','["block","alert","audit"]','0 2 * * *','admin','2026-02-01T00:00:00Z',856,0.95,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_rule_packs WHERE id = 'rp-1');
INSERT INTO dlp_scan_rule_packs (id, tenant_id, name, description, category, status, version, rules, approval, compatible_engines, data_sources, sensitivity_level, false_positive_strategy, last_test_result, logic_mode, published_version, rollout, trigger_actions, schedule, created_by, published_at, hit_count_7d, accuracy, created_at, updated_at)
SELECT 'rp-2','t-default','财务数据检测包','财务报表/预算/薪酬等财务数据关键词检测','scenario','published','1.0','[{"ruleId":"dr-3","ruleName":"财务报表关键词","ruleType":"keyword","priority":95,"enabled":true},{"ruleId":"dr-5","ruleName":"银行卡号(Luhn)","ruleType":"identifier","priority":80,"enabled":true}]','{"required":true,"reviewer":"CFO","approvedBy":"admin","approvedAt":"2026-01-15T00:00:00Z"}','["engine-v1"]','["file","email","network"]','critical','关键词+Luhn校验','{"confidence":0.9,"falsePositiveRate":0.08,"passed":true,"testedAt":"2026-01-15"}','any','1.0','{"canaryPercent":100,"environment":"prod"}','["block","audit"]','0 3 * * *','admin','2026-01-15T00:00:00Z',847,0.9,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_rule_packs WHERE id = 'rp-2');
INSERT INTO dlp_scan_rule_packs (id, tenant_id, name, description, category, status, version, rules, approval, compatible_engines, data_sources, sensitivity_level, false_positive_strategy, last_test_result, logic_mode, published_version, rollout, trigger_actions, schedule, created_by, published_at, hit_count_7d, accuracy, created_at, updated_at)
SELECT 'rp-3','t-default','源代码防泄露包','源代码特征+API密钥检测','data-source','testing','0.9','[{"ruleId":"dr-4","ruleName":"源代码特征","ruleType":"keyword","priority":85,"enabled":true},{"ruleId":"dr-6","ruleName":"API 密钥模式","ruleType":"regex","priority":95,"enabled":true}]','{"required":true,"reviewer":"研发主管"}','["engine-v2"]','["file","browser","network"]','high','关键词+正则','{"confidence":0.88,"falsePositiveRate":0.1,"passed":true,"testedAt":"2026-03-01"}','weighted',NULL,'{"canaryPercent":50,"environment":"staging"}','["alert","audit"]','0 4 * * *','admin',NULL,342,0.88,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_rule_packs WHERE id = 'rp-3');

-- 敏感扫描任务（4 条）+ 发现（8 条）
INSERT INTO dlp_scan_tasks (id, tenant_id, name, status, execution_mode, strategy_mode, evidence_mode, rule_pack_id, rule_pack_version, path_scopes, file_types, exclude_patterns, progress, target_count, completed_target_count, scanned_files, scanned_bytes, finding_count, high_risk_finding_count, total_files, total_bytes, max_file_size_mb, max_concurrency, report_interval_sec, cron, schedule_at, started_at, finished_at, last_progress_at, created_by, created_at)
SELECT 'st-1','t-default','财务部全量敏感扫描','completed','immediate','full','summary','rp-1','1.2','["/财务/","/共享/"]','[".xlsx",".csv",".pdf"]','["*.tmp","*.bak"]',100,5,5,12480,5242880,12,4,12480,5242880,256,8,30,NULL,NULL,'2026-03-10T08:00:00Z','2026-03-10T08:30:00Z','2026-03-10T08:30:00Z','admin','2026-03-10T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_tasks WHERE id = 'st-1');
INSERT INTO dlp_scan_tasks (id, tenant_id, name, status, execution_mode, strategy_mode, evidence_mode, rule_pack_id, rule_pack_version, path_scopes, file_types, exclude_patterns, progress, target_count, completed_target_count, scanned_files, scanned_bytes, finding_count, high_risk_finding_count, total_files, total_bytes, max_file_size_mb, max_concurrency, report_interval_sec, cron, schedule_at, started_at, finished_at, last_progress_at, created_by, created_at)
SELECT 'st-2','t-default','研发部源码扫描','running','immediate','incremental','full','rp-3','0.9','["/研发/"]','[".java",".py",".js"]','["*/node_modules/*"]',68,3,2,8420,3145728,5,2,12300,4600000,128,4,15,NULL,NULL,'2026-03-12T09:00:00Z',NULL,'2026-03-12T09:15:00Z','admin','2026-03-12T09:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_tasks WHERE id = 'st-2');
INSERT INTO dlp_scan_tasks (id, tenant_id, name, status, execution_mode, strategy_mode, evidence_mode, rule_pack_id, rule_pack_version, path_scopes, file_types, exclude_patterns, progress, target_count, completed_target_count, scanned_files, scanned_bytes, finding_count, high_risk_finding_count, total_files, total_bytes, max_file_size_mb, max_concurrency, report_interval_sec, cron, schedule_at, started_at, finished_at, last_progress_at, created_by, created_at)
SELECT 'st-3','t-default','HR部周期扫描','scheduled','periodic','incremental','summary','rp-1','1.2','["/HR/"]','[".xlsx",".docx"]','[]',0,2,0,0,0,0,0,820,204800,256,4,30,'0 2 * * 0','2026-03-14T02:00:00Z',NULL,NULL,NULL,'admin','2026-03-11T10:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_tasks WHERE id = 'st-3');
INSERT INTO dlp_scan_tasks (id, tenant_id, name, status, execution_mode, strategy_mode, evidence_mode, rule_pack_id, rule_pack_version, path_scopes, file_types, exclude_patterns, progress, target_count, completed_target_count, scanned_files, scanned_bytes, finding_count, high_risk_finding_count, total_files, total_bytes, max_file_size_mb, max_concurrency, report_interval_sec, cron, schedule_at, started_at, finished_at, last_progress_at, created_by, created_at)
SELECT 'st-4','t-default','法务部文档扫描','failed','immediate','full','none','rp-2','1.0','["/法务/"]','[".pdf",".docx"]','[]',45,2,1,320,1048576,1,1,720,2048000,256,2,30,NULL,NULL,'2026-03-09T14:00:00Z',NULL,'2026-03-09T14:10:00Z','admin','2026-03-09T14:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_tasks WHERE id = 'st-4');

INSERT INTO dlp_scan_findings (id, task_id, tenant_id, agent_id, category, confidence, evidence_ref, file_hash, file_path, file_size, rule_id, rule_name, severity, masked_snippet, found_at)
SELECT 'sf-1','st-1','t-default','a-1','PII',0.95,NULL,'sha256:abc1','/财务/薪酬.xlsx',24000,'dr-1','身份证号检测','critical','身份证号 1101************1234','2026-03-10T08:10:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_findings WHERE id = 'sf-1');
INSERT INTO dlp_scan_findings (id, task_id, tenant_id, agent_id, category, confidence, evidence_ref, file_hash, file_path, file_size, rule_id, rule_name, severity, masked_snippet, found_at)
SELECT 'sf-2','st-1','t-default','a-1','PII',0.9,NULL,'sha256:abc2','/财务/名单.csv',12000,'dr-2','手机号检测','high','手机号 138****5678','2026-03-10T08:15:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_findings WHERE id = 'sf-2');
INSERT INTO dlp_scan_findings (id, task_id, tenant_id, agent_id, category, confidence, evidence_ref, file_hash, file_path, file_size, rule_id, rule_name, severity, masked_snippet, found_at)
SELECT 'sf-3','st-1','t-default','a-1','财务',0.85,NULL,'sha256:abc3','/财务/年报.xlsx',48000,'dr-3','财务报表关键词','critical','关键词: 财务报表/年报','2026-03-10T08:20:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_findings WHERE id = 'sf-3');
INSERT INTO dlp_scan_findings (id, task_id, tenant_id, agent_id, category, confidence, evidence_ref, file_hash, file_path, file_size, rule_id, rule_name, severity, masked_snippet, found_at)
SELECT 'sf-4','st-2','t-default','a-2','源代码',0.8,NULL,'sha256:def1','/研发/main.java',8000,'dr-4','源代码特征','high','关键词: import / public class','2026-03-12T09:10:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_findings WHERE id = 'sf-4');
INSERT INTO dlp_scan_findings (id, task_id, tenant_id, agent_id, category, confidence, evidence_ref, file_hash, file_path, file_size, rule_id, rule_name, severity, masked_snippet, found_at)
SELECT 'sf-5','st-2','t-default','a-2','密钥',0.96,NULL,'sha256:def2','/研发/config.env',2000,'dr-6','API 密钥模式','critical','AWS Key: AKIA********','2026-03-12T09:12:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_findings WHERE id = 'sf-5');
INSERT INTO dlp_scan_findings (id, task_id, tenant_id, agent_id, category, confidence, evidence_ref, file_hash, file_path, file_size, rule_id, rule_name, severity, masked_snippet, found_at)
SELECT 'sf-6','st-4','t-default','a-5','财务',0.7,NULL,'sha256:ghi1','/法务/合同.pdf',320000,'dr-3','财务报表关键词','medium','关键词: 预算','2026-03-09T14:05:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_scan_findings WHERE id = 'sf-6');

-- ===================== 告警与事件闭环种子数据（t-default，幂等） =====================

-- 告警规则（8 条，覆盖各 type/severity/lifecycle）
INSERT INTO dlp_alert_rules (id, tenant_id, name, description, type, severity, lifecycle, enabled, version, hit_count, sources, tags, condition_group, actions, scope, governance, threshold, time_window, mitre_mappings, validation, created_by, last_updated_by, created_at, updated_at)
SELECT 'ar-1','t-default','财务数据外发聚合告警','同一用户 1 小时内多次外发财务数据聚合告警','aggregation','high','published',TRUE,2,128,'["dlp"]','["财务","外发"]','{"logic":"AND","conditions":[{"field":"dataCategory","operator":"eq","value":"financial_report"},{"field":"action","operator":"eq","value":"email.send"}]}','[{"order":1,"type":"aggregate","params":{"window":"1h"}}]','{"channels":["email","network"],"orgUnits":["财务部"],"severityRange":["high","critical"],"assetScopes":["endpoint"]}','{"owner":"张三","reviewCycle":"monthly","rollout":"canary","linkedPlaybook":"pb-1","expireAt":"2026-12-31T00:00:00Z"}','{"count":5,"field":"user"}','{"unit":"hours","value":1}','[{"tactic":"exfiltration","technique":"T1041","subtechnique":"T1041.001"}]','{"falsePositiveRate":"2.1%","lastTestedAt":"2026-07-01T08:00:00Z","recommendedMode":"alert","recentHits":128,"testHistory":[{"version":1,"changeType":"published","changeSummary":"初版","changedBy":"张三","changedAt":"2026-06-01T08:00:00Z","passed":true,"matchCount":5}]}','张三','张三','2026-06-01T08:00:00Z','2026-07-15T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_rules WHERE id = 'ar-1');
INSERT INTO dlp_alert_rules (id, tenant_id, name, description, type, severity, lifecycle, enabled, version, hit_count, sources, tags, condition_group, actions, scope, governance, threshold, time_window, mitre_mappings, validation, created_by, last_updated_by, created_at, updated_at)
SELECT 'ar-2','t-default','源代码批量上传关联告警','检测 5 分钟内源代码向公网仓库批量上传的关联行为','correlation','critical','published',TRUE,3,89,'["dlp","ueba"]','["源代码","上传"]','{"logic":"AND","conditions":[{"field":"classification","operator":"in","value":["source_code","secret_key"]},{"field":"destination","operator":"regex","value":"github|gitee"}]}','[{"order":1,"type":"create_incident","params":{"severity":"critical"}},{"order":2,"type":"isolate_host","params":{}}]','{"channels":["browser","network"],"orgUnits":["研发部"],"severityRange":["critical"],"assetScopes":["endpoint"]}','{"owner":"李四","reviewCycle":"weekly","rollout":"full","linkedPlaybook":"pb-2","expireAt":"2026-12-31T00:00:00Z"}','{"count":3}','{"unit":"minutes","value":5}','[{"tactic":"exfiltration","technique":"T1567","subtechnique":"T1567.001"}]','{"falsePositiveRate":"1.3%","lastTestedAt":"2026-07-10T08:00:00Z","recommendedMode":"block","recentHits":89,"testHistory":[]}','李四','李四','2026-06-10T08:00:00Z','2026-07-20T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_rules WHERE id = 'ar-2');
INSERT INTO dlp_alert_rules (id, tenant_id, name, description, type, severity, lifecycle, enabled, version, hit_count, sources, tags, condition_group, actions, scope, governance, threshold, time_window, mitre_mappings, validation, created_by, last_updated_by, created_at, updated_at)
SELECT 'ar-3','t-default','USB 拷贝升级告警','USB 拷贝行为升级为高严重告警','escalation','medium','published',TRUE,1,421,'["dlp"]','["USB","拷贝"]','{"logic":"AND","conditions":[{"field":"channel","operator":"eq","value":"usb"},{"field":"fileSize","operator":"gt","value":100}]}','[{"order":1,"type":"escalate","params":{"severity":"high"}},{"order":2,"type":"notify","params":{"channel":"sms"}}]','{"channels":["usb"],"orgUnits":["全部"],"severityRange":["medium","high"],"assetScopes":["endpoint"]}','{"owner":"王五","reviewCycle":"monthly","rollout":"full","linkedPlaybook":"","expireAt":"2026-12-31T00:00:00Z"}','{"count":1}','{"unit":"minutes","value":1}','[]','{"falsePositiveRate":"5.0%","lastTestedAt":"2026-07-05T08:00:00Z","recommendedMode":"alert","recentHits":421,"testHistory":[]}','王五','王五','2026-06-15T08:00:00Z','2026-07-18T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_rules WHERE id = 'ar-3');
INSERT INTO dlp_alert_rules (id, tenant_id, name, description, type, severity, lifecycle, enabled, version, hit_count, sources, tags, condition_group, actions, scope, governance, threshold, time_window, mitre_mappings, validation, created_by, last_updated_by, created_at, updated_at)
SELECT 'ar-4','t-default','已知扫描器抑制规则','抑制已知漏洞扫描器的重复告警','suppression','low','published',TRUE,1,2103,'["nids"]','["抑制","扫描器"]','{"logic":"OR","conditions":[{"field":"sourceIp","operator":"in","value":["10.0.0.1","10.0.0.2"]},{"field":"signature","operator":"eq","value":"scanner"}]}','[{"order":1,"type":"suppress","params":{"duration":"24h"}}]','{"channels":["network"],"orgUnits":["全部"],"severityRange":["low"],"assetScopes":["server"]}','{"owner":"赵六","reviewCycle":"quarterly","rollout":"full","linkedPlaybook":"","expireAt":"2027-01-31T00:00:00Z"}','{"count":100}','{"unit":"minutes","value":10}','[]','{"falsePositiveRate":"0.5%","lastTestedAt":"2026-07-01T08:00:00Z","recommendedMode":"block","recentHits":2103,"testHistory":[]}','赵六','赵六','2026-05-20T08:00:00Z','2026-07-01T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_rules WHERE id = 'ar-4');
INSERT INTO dlp_alert_rules (id, tenant_id, name, description, type, severity, lifecycle, enabled, version, hit_count, sources, tags, condition_group, actions, scope, governance, threshold, time_window, mitre_mappings, validation, created_by, last_updated_by, created_at, updated_at)
SELECT 'ar-5','t-default','HIDS 提权行为关联告警','进程提权与可疑命令行关联','correlation','critical','testing',FALSE,1,0,'["hids"]','["提权","命令行"]','{"logic":"AND","conditions":[{"field":"eventType","operator":"eq","value":"privilege_escalation"}]}','[{"order":1,"type":"run_playbook","params":{"playbook":"pb-3"}}]','{"channels":["device"],"orgUnits":["全部"],"severityRange":["critical"],"assetScopes":["endpoint"]}','{"owner":"李四","reviewCycle":"weekly","rollout":"canary","linkedPlaybook":"pb-3","expireAt":"2026-12-31T00:00:00Z"}','{"count":1}','{"unit":"minutes","value":1}','[{"tactic":"privilege_escalation","technique":"T1068"}]','{"falsePositiveRate":"3.0%","lastTestedAt":"2026-07-12T08:00:00Z","recommendedMode":"alert","recentHits":0,"testHistory":[]}','李四','李四','2026-07-01T08:00:00Z','2026-07-22T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_rules WHERE id = 'ar-5');
INSERT INTO dlp_alert_rules (id, tenant_id, name, description, type, severity, lifecycle, enabled, version, hit_count, sources, tags, condition_group, actions, scope, governance, threshold, time_window, mitre_mappings, validation, created_by, last_updated_by, created_at, updated_at)
SELECT 'ar-6','t-default','UEBA 异常登录时间告警','非工作时间异常登录关联','aggregation','medium','draft',FALSE,1,0,'["ueba"]','["UEBA","登录"]','{"logic":"AND","conditions":[{"field":"hour","operator":"gt","value":22}]}','[{"order":1,"type":"tag","params":{"tag":"off-hours"}},{"order":2,"type":"notify","params":{"channel":"im"}}]','{"channels":[],"orgUnits":["全部"],"severityRange":["medium"],"assetScopes":["endpoint","server"]}','{"owner":"王五","reviewCycle":"monthly","rollout":"canary","linkedPlaybook":"","expireAt":"2026-12-31T00:00:00Z"}','{"count":3}','{"unit":"hours","value":1}','[]','{"falsePositiveRate":"8.0%","lastTestedAt":"","recommendedMode":"alert","recentHits":0,"testHistory":[]}','王五','王五','2026-07-20T08:00:00Z','2026-07-25T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_rules WHERE id = 'ar-6');
INSERT INTO dlp_alert_rules (id, tenant_id, name, description, type, severity, lifecycle, enabled, version, hit_count, sources, tags, condition_group, actions, scope, governance, threshold, time_window, mitre_mappings, validation, created_by, last_updated_by, created_at, updated_at)
SELECT 'ar-7','t-default','旧版邮件外发抑制（已归档）','旧版规则，已归档不再生效','suppression','low','archived',FALSE,5,0,'["dlp"]','["邮件","归档"]','{"logic":"AND","conditions":[{"field":"channel","operator":"eq","value":"email"}]}','[{"order":1,"type":"suppress","params":{"duration":"1h"}}]','{"channels":["email"],"orgUnits":[],"severityRange":["low"],"assetScopes":[]}','{"owner":"赵六","reviewCycle":"quarterly","rollout":"full","linkedPlaybook":"","expireAt":"2026-06-30T00:00:00Z"}','{"count":50}','{"unit":"minutes","value":30}','[]','{"falsePositiveRate":"15.0%","lastTestedAt":"2026-03-01T08:00:00Z","recommendedMode":"alert","recentHits":0,"testHistory":[]}','赵六','赵六','2026-01-10T08:00:00Z','2026-06-30T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_rules WHERE id = 'ar-7');
INSERT INTO dlp_alert_rules (id, tenant_id, name, description, type, severity, lifecycle, enabled, version, hit_count, sources, tags, condition_group, actions, scope, governance, threshold, time_window, mitre_mappings, validation, created_by, last_updated_by, created_at, updated_at)
SELECT 'ar-8','t-default','AIDR AI 输入敏感数据告警','AI 应用输入含敏感数据','aggregation','high','published',TRUE,1,67,'["aidr"]','["AI","敏感数据"]','{"logic":"AND","conditions":[{"field":"classification","operator":"exists","value":null}]}','[{"order":1,"type":"notify","params":{"channel":"im"}},{"order":2,"type":"escalate","params":{"severity":"critical"}}]','{"channels":["external_ai"],"orgUnits":["全部"],"severityRange":["high","critical"],"assetScopes":["endpoint"]}','{"owner":"张三","reviewCycle":"monthly","rollout":"canary","linkedPlaybook":"pb-1","expireAt":"2026-12-31T00:00:00Z"}','{"count":1}','{"unit":"minutes","value":5}','[]','{"falsePositiveRate":"2.5%","lastTestedAt":"2026-07-18T08:00:00Z","recommendedMode":"alert","recentHits":67,"testHistory":[]}','张三','张三','2026-07-05T08:00:00Z','2026-07-25T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_rules WHERE id = 'ar-8');

-- 告警规则版本（ar-1 两条快照）
INSERT INTO dlp_alert_rule_versions (id, tenant_id, rule_id, version, change_type, change_summary, changed_by, changed_at, snapshot)
SELECT 'arv-1','t-default','ar-1',1,'created','规则创建','张三','2026-06-01T08:00:00Z','{"name":"财务数据外发聚合告警","lifecycle":"draft","enabled":false}'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_rule_versions WHERE id = 'arv-1');
INSERT INTO dlp_alert_rule_versions (id, tenant_id, rule_id, version, change_type, change_summary, changed_by, changed_at, snapshot)
SELECT 'arv-2','t-default','ar-1',2,'published','发布并启用','张三','2026-07-15T08:00:00Z','{"name":"财务数据外发聚合告警","lifecycle":"published","enabled":true}'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_rule_versions WHERE id = 'arv-2');

-- 告警分组（4 组）
INSERT INTO dlp_alert_groups (id, tenant_id, title, severity, rule_name, aggregation_key, member_count, first_time, last_time, entities, status, created_at, updated_at)
SELECT 'ag-1','t-default','财务数据外发告警组','high','财务数据外发聚合告警','cat:financial_report',3,'2026-07-20T08:00:00Z','2026-07-20T09:30:00Z','["张三","fin-01"]','open','2026-07-20T08:00:00Z','2026-07-20T09:30:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_groups WHERE id = 'ag-1');
INSERT INTO dlp_alert_groups (id, tenant_id, title, severity, rule_name, aggregation_key, member_count, first_time, last_time, entities, status, created_at, updated_at)
SELECT 'ag-2','t-default','源代码上传告警组','critical','源代码批量上传关联告警','cat:source_code',2,'2026-07-22T14:00:00Z','2026-07-22T14:10:00Z','["李四","rd-01"]','investigating','2026-07-22T14:00:00Z','2026-07-22T14:10:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_groups WHERE id = 'ag-2');
INSERT INTO dlp_alert_groups (id, tenant_id, title, severity, rule_name, aggregation_key, member_count, first_time, last_time, entities, status, created_at, updated_at)
SELECT 'ag-3','t-default','USB 拷贝告警组','medium','USB 拷贝升级告警','cat:usb',4,'2026-07-18T10:00:00Z','2026-07-19T11:00:00Z','["王五","fin-02"]','open','2026-07-18T10:00:00Z','2026-07-19T11:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_groups WHERE id = 'ag-3');
INSERT INTO dlp_alert_groups (id, tenant_id, title, severity, rule_name, aggregation_key, member_count, first_time, last_time, entities, status, created_at, updated_at)
SELECT 'ag-4','t-default','AI 输入敏感数据告警组','high','AIDR AI 输入敏感数据告警','cat:ai_input',2,'2026-07-24T09:00:00Z','2026-07-24T09:05:00Z','["张三"]','open','2026-07-24T09:00:00Z','2026-07-24T09:05:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_groups WHERE id = 'ag-4');

-- 告警队列（16 条，覆盖各 severity/status/assignee/group）
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-1','t-default','critical','财务报表通过邮件外发','检测到财务报表.xlsx 通过邮件外发至外部邮箱','zhangsan','fin-01.corp','dlp','2026-07-20T08:05:00Z','open','/财务/财务报表.xlsx',240000,'finance@example.com','ar-1','财务数据外发聚合告警','李四','2026-07-20T10:05:00Z','ag-1','cat:financial_report','2026-07-20T08:05:00Z','2026-07-20T08:05:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-1');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-2','t-default','high','财务名单外发','财务名单.csv 外发','zhangsan','fin-01.corp','dlp','2026-07-20T08:30:00Z','investigating','/财务/名单.csv',12000,'finance@example.com','ar-1','财务数据外发聚合告警','李四','2026-07-20T10:30:00Z','ag-1','cat:financial_report','2026-07-20T08:30:00Z','2026-07-20T09:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-2');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-3','t-default','high','源代码上传至公网仓库','main.java 上传至 github','lisi','rd-01.corp','dlp','2026-07-22T14:00:00Z','investigating','/研发/main.java',8000,'github.com/user/repo','ar-2','源代码批量上传关联告警','李四','2026-07-22T16:00:00Z','ag-2','cat:source_code','2026-07-22T14:00:00Z','2026-07-22T14:05:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-3');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-4','t-default','critical','API 密钥泄露','config.env 含 AWS Key 上传','lisi','rd-01.corp','dlp','2026-07-22T14:10:00Z','open','/研发/config.env',2000,'github.com/user/repo','ar-2','源代码批量上传关联告警',NULL,NULL,'ag-2','cat:source_code','2026-07-22T14:10:00Z','2026-07-22T14:10:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-4');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-5','t-default','medium','USB 拷贝大文件','U盘拷贝设计图.dwg','wangwu','fin-02.corp','dlp','2026-07-18T10:00:00Z','open','/设计/设计图.dwg',1200000,NULL,'ar-3','USB 拷贝升级告警','王五','2026-07-18T12:00:00Z','ag-3','cat:usb','2026-07-18T10:00:00Z','2026-07-18T10:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-5');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-6','t-default','high','USB 拷贝源代码','U盘拷贝 src 目录','wangwu','fin-02.corp','dlp','2026-07-19T11:00:00Z','closed','/研发/src.zip',5000000,NULL,'ar-3','USB 拷贝升级告警','王五',NULL,'ag-3','cat:usb','2026-07-19T11:00:00Z','2026-07-19T15:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-6');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-7','t-default','high','AI 输入含身份证号','向 LLM 提交含 PII 的提示词','zhangsan','fin-01.corp','aidr','2026-07-24T09:00:00Z','open',NULL,NULL,'api.llm.example','ar-8','AIDR AI 输入敏感数据告警','张三','2026-07-24T11:00:00Z','ag-4','cat:ai_input','2026-07-24T09:00:00Z','2026-07-24T09:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-7');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-8','t-default','critical','HIDS 提权行为','sudo 提权至 root','lisi','rd-02.corp','hids','2026-07-23T02:00:00Z','investigating',NULL,NULL,NULL,'ar-5','HIDS 提权行为关联告警','李四','2026-07-23T04:00:00Z',NULL,NULL,'2026-07-23T02:00:00Z','2026-07-23T02:30:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-8');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-9','t-default','low','已知扫描器告警（已抑制）','内网扫描器重复触发','admin','srv-01.corp','nids','2026-07-25T01:00:00Z','closed',NULL,NULL,NULL,'ar-4','已知扫描器抑制规则',NULL,NULL,NULL,NULL,'2026-07-25T01:00:00Z','2026-07-25T02:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-9');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-10','t-default','medium','USB 拷贝文档','U盘拷贝合同.pdf','zhaoliu','legal-01.corp','dlp','2026-07-19T16:00:00Z','open','/法务/合同.pdf',320000,NULL,'ar-3','USB 拷贝升级告警','王五','2026-07-19T18:00:00Z','ag-3','cat:usb','2026-07-19T16:00:00Z','2026-07-19T16:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-10');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-11','t-default','critical','薪酬表外发至网盘','薪酬.xlsx 上传至网盘','zhangsan','fin-01.corp','dlp','2026-07-26T08:00:00Z','open','/财务/薪酬.xlsx',24000,'pan.example.com','ar-1','财务数据外发聚合告警','李四','2026-07-26T10:00:00Z','ag-1','cat:financial_report','2026-07-26T08:00:00Z','2026-07-26T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-11');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-12','t-default','high','进程异常命令行','powershell 编码执行','lisi','rd-02.corp','hids','2026-07-26T03:00:00Z','open',NULL,NULL,NULL,'ar-5','HIDS 提权行为关联告警','李四','2026-07-26T05:00:00Z',NULL,NULL,'2026-07-26T03:00:00Z','2026-07-26T03:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-12');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-13','t-default','medium','UEBA 非工作时间登录','凌晨登录 HR 系统','zhaoliu','hr-01.corp','ueba','2026-07-26T23:30:00Z','investigating',NULL,NULL,NULL,'ar-6','UEBA 异常登录时间告警','王五','2026-07-27T01:30:00Z',NULL,NULL,'2026-07-26T23:30:00Z','2026-07-27T00:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-13');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-14','t-default','high','AI 输入含财务数据','向 LLM 粘贴财务数据','zhangsan','fin-01.corp','aidr','2026-07-24T09:05:00Z','closed',NULL,NULL,'api.llm.example','ar-8','AIDR AI 输入敏感数据告警','张三',NULL,'ag-4','cat:ai_input','2026-07-24T09:05:00Z','2026-07-24T10:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-14');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-15','t-default','critical','数据库导出至外部存储','mysqldump 上传至 OSS','admin','srv-db.corp','dlp','2026-07-27T06:00:00Z','open','/backup/dump.sql',88000000,'oss.example.com','ar-1','财务数据外发聚合告警','李四','2026-07-27T08:00:00Z',NULL,NULL,'2026-07-27T06:00:00Z','2026-07-27T06:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-15');
INSERT INTO dlp_alerts (id, tenant_id, severity, title, description, user_account, hostname, source, time, status, file_path, file_size, dest_url, rule_id, rule_name, assignee, sla_deadline, group_id, aggregation_key, created_at, updated_at)
SELECT 'al-16','t-default','low','IM 发送截图','IM 发送含 PII 截图','wangwu','fin-02.corp','dlp','2026-07-27T09:00:00Z','closed','/tmp/screenshot.png',500000,NULL,'ar-7','旧版邮件外发抑制（已归档）',NULL,NULL,NULL,NULL,'2026-07-27T09:00:00Z','2026-07-27T09:30:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alerts WHERE id = 'al-16');

-- 已关闭告警的处置报告（al-6 / al-14 / al-16）
UPDATE dlp_alerts SET disposal_report='{"summary":"确认内部研发备份，误报","rootCause":"开发人员合规拷贝","steps":"1.核实身份 2.补登记","conclusion":"false_positive","ticketId":"T-1001"}', closed_at='2026-07-19T15:00:00Z' WHERE id='al-6' AND disposal_report IS NULL;
UPDATE dlp_alerts SET disposal_report='{"summary":"已教育并加白名单","rootCause":"员工合规使用AI","steps":"1.沟通 2.配置白名单","conclusion":"resolved","ticketId":"T-1002"}', closed_at='2026-07-24T10:00:00Z' WHERE id='al-14' AND disposal_report IS NULL;
UPDATE dlp_alerts SET disposal_report='{"summary":"截图为公开资料","rootCause":"无敏感内容","steps":"1.复核","conclusion":"false_positive","ticketId":"T-1003"}', closed_at='2026-07-27T09:30:00Z' WHERE id='al-16' AND disposal_report IS NULL;

-- 告警时间线（al-1 / al-2 各 2 条）
INSERT INTO dlp_alert_timeline (id, tenant_id, alert_id, type, operator, operator_avatar, content, mentions, time)
SELECT 'tl-1','t-default','al-1','assign','系统','/avatars/system.png','告警自动分配给 李四','["李四"]','2026-07-20T08:06:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_timeline WHERE id = 'tl-1');
INSERT INTO dlp_alert_timeline (id, tenant_id, alert_id, type, operator, operator_avatar, content, mentions, time)
SELECT 'tl-2','t-default','al-1','status_change','李四','/avatars/li.png','状态变更为 调查中','[]','2026-07-20T08:30:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_timeline WHERE id = 'tl-2');
INSERT INTO dlp_alert_timeline (id, tenant_id, alert_id, type, operator, operator_avatar, content, mentions, time)
SELECT 'tl-3','t-default','al-2','assign','系统','/avatars/system.png','告警自动分配给 李四','["李四"]','2026-07-20T08:31:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_timeline WHERE id = 'tl-3');
INSERT INTO dlp_alert_timeline (id, tenant_id, alert_id, type, operator, operator_avatar, content, mentions, time)
SELECT 'tl-4','t-default','al-2','comment','李四','/avatars/li.png','需要联系用户核实','[]','2026-07-20T09:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_timeline WHERE id = 'tl-4');

-- 告警评论（al-2）
INSERT INTO dlp_alert_comments (id, tenant_id, alert_id, author, content, mentions, time)
SELECT 'cm-1','t-default','al-2','李四','需要联系用户核实外发目的','[]','2026-07-20T09:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_alert_comments WHERE id = 'cm-1');

-- 安全事件（5 条）
INSERT INTO dlp_incidents (id, tenant_id, title, severity, status, assignee, description, risk_score, alert_count, duration, created_at, updated_at)
SELECT 'ic-1','t-default','财务数据外发事件','high','investigating','李四','多条财务数据外发告警聚合',78,2,'2h','2026-07-20T08:10:00Z','2026-07-20T10:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_incidents WHERE id = 'ic-1');
INSERT INTO dlp_incidents (id, tenant_id, title, severity, status, assignee, description, risk_score, alert_count, duration, created_at, updated_at)
SELECT 'ic-2','t-default','源代码泄露事件','critical','open','李四','源代码与密钥上传至公网仓库',92,2,'30m','2026-07-22T14:15:00Z','2026-07-22T14:45:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_incidents WHERE id = 'ic-2');
INSERT INTO dlp_incidents (id, tenant_id, title, severity, status, assignee, description, risk_score, alert_count, duration, created_at, updated_at)
SELECT 'ic-3','t-default','USB 拷贝事件','medium','resolved','王五','U盘拷贝敏感设计图',45,2,'5h','2026-07-18T10:30:00Z','2026-07-18T15:30:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_incidents WHERE id = 'ic-3');
INSERT INTO dlp_incidents (id, tenant_id, title, severity, status, assignee, description, risk_score, alert_count, duration, created_at, updated_at)
SELECT 'ic-4','t-default','AI 输入敏感数据事件','high','closed','张三','AI 应用输入含 PII',62,2,'1h','2026-07-24T09:10:00Z','2026-07-24T10:10:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_incidents WHERE id = 'ic-4');
INSERT INTO dlp_incidents (id, tenant_id, title, severity, status, assignee, description, risk_score, alert_count, duration, created_at, updated_at)
SELECT 'ic-5','t-default','HIDS 提权事件','critical','open','李四','凌晨提权与异常命令行',88,2,'4h','2026-07-23T02:30:00Z','2026-07-23T06:30:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_incidents WHERE id = 'ic-5');

-- 事件-告警关联
INSERT INTO dlp_incident_alerts (incident_id, alert_id) SELECT 'ic-1','al-1' WHERE NOT EXISTS (SELECT 1 FROM dlp_incident_alerts WHERE incident_id='ic-1' AND alert_id='al-1');
INSERT INTO dlp_incident_alerts (incident_id, alert_id) SELECT 'ic-1','al-2' WHERE NOT EXISTS (SELECT 1 FROM dlp_incident_alerts WHERE incident_id='ic-1' AND alert_id='al-2');
INSERT INTO dlp_incident_alerts (incident_id, alert_id) SELECT 'ic-2','al-3' WHERE NOT EXISTS (SELECT 1 FROM dlp_incident_alerts WHERE incident_id='ic-2' AND alert_id='al-3');
INSERT INTO dlp_incident_alerts (incident_id, alert_id) SELECT 'ic-2','al-4' WHERE NOT EXISTS (SELECT 1 FROM dlp_incident_alerts WHERE incident_id='ic-2' AND alert_id='al-4');
INSERT INTO dlp_incident_alerts (incident_id, alert_id) SELECT 'ic-3','al-5' WHERE NOT EXISTS (SELECT 1 FROM dlp_incident_alerts WHERE incident_id='ic-3' AND alert_id='al-5');
INSERT INTO dlp_incident_alerts (incident_id, alert_id) SELECT 'ic-3','al-6' WHERE NOT EXISTS (SELECT 1 FROM dlp_incident_alerts WHERE incident_id='ic-3' AND alert_id='al-6');
INSERT INTO dlp_incident_alerts (incident_id, alert_id) SELECT 'ic-4','al-7' WHERE NOT EXISTS (SELECT 1 FROM dlp_incident_alerts WHERE incident_id='ic-4' AND alert_id='al-7');
INSERT INTO dlp_incident_alerts (incident_id, alert_id) SELECT 'ic-4','al-14' WHERE NOT EXISTS (SELECT 1 FROM dlp_incident_alerts WHERE incident_id='ic-4' AND alert_id='al-14');
INSERT INTO dlp_incident_alerts (incident_id, alert_id) SELECT 'ic-5','al-8' WHERE NOT EXISTS (SELECT 1 FROM dlp_incident_alerts WHERE incident_id='ic-5' AND alert_id='al-8');
INSERT INTO dlp_incident_alerts (incident_id, alert_id) SELECT 'ic-5','al-12' WHERE NOT EXISTS (SELECT 1 FROM dlp_incident_alerts WHERE incident_id='ic-5' AND alert_id='al-12');

-- 证据中心（10 条）
INSERT INTO dlp_evidence (id, tenant_id, title, type, source, severity, preservation_status, hash, size, owner, summary, tags, linked_asset, linked_event_id, linked_incident_id, retention, collected_at, chain_of_custody, control_points, preview, linked_objects, created_at)
SELECT 'ev-1','t-default','财务报表.xlsx（证据）','file','DLP','critical','preserved','sha256:ev1','240KB','李四','财务报表外发证据文件','["财务","外发"]','fin-01.corp','al-1','ic-1','90天','2026-07-20T08:07:00Z','[{"action":"采集","actor":"系统","time":"2026-07-20T08:07:00Z"},{"action":"固化","actor":"李四","time":"2026-07-20T08:10:00Z"}]','["完整性校验","访问审计"]','{"highlights":["财务报表"],"lines":["第一行 财务报表","第二行 薪酬"]}','[{"label":"关联告警","value":"al-1","route":"/dlp/alerts/al-1"},{"label":"关联事件","value":"ic-1"}]','2026-07-20T08:07:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_evidence WHERE id = 'ev-1');
INSERT INTO dlp_evidence (id, tenant_id, title, type, source, severity, preservation_status, hash, size, owner, summary, tags, linked_asset, linked_event_id, linked_incident_id, retention, collected_at, chain_of_custody, control_points, preview, linked_objects, created_at)
SELECT 'ev-2','t-default','main.java（源代码证据）','file','DLP','critical','preserved','sha256:ev2','8KB','李四','源代码上传证据','["源代码"]','rd-01.corp','al-3','ic-2','180天','2026-07-22T14:01:00Z','[{"action":"采集","actor":"系统","time":"2026-07-22T14:01:00Z"}]','["完整性校验"]','{"highlights":["public class"],"lines":["public class Main {}"]}','[{"label":"关联告警","value":"al-3"}]','2026-07-22T14:01:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_evidence WHERE id = 'ev-2');
INSERT INTO dlp_evidence (id, tenant_id, title, type, source, severity, preservation_status, hash, size, owner, summary, tags, linked_asset, linked_event_id, linked_incident_id, retention, collected_at, chain_of_custody, control_points, preview, linked_objects, created_at)
SELECT 'ev-3','t-default','config.env（密钥证据）','file','DLP','critical','archived','sha256:ev3','2KB','李四','API 密钥泄露证据','["密钥","泄露"]','rd-01.corp','al-4','ic-2','365天','2026-07-22T14:11:00Z','[{"action":"采集","actor":"系统","time":"2026-07-22T14:11:00Z"},{"action":"归档","actor":"李四","time":"2026-07-22T15:00:00Z"}]','["完整性校验","访问审计"]','{"highlights":["AKIA"],"lines":["AWS_KEY=AKIA****"]}','[{"label":"关联告警","value":"al-4"}]','2026-07-22T14:11:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_evidence WHERE id = 'ev-3');
INSERT INTO dlp_evidence (id, tenant_id, title, type, source, severity, preservation_status, hash, size, owner, summary, tags, linked_asset, linked_event_id, linked_incident_id, retention, collected_at, chain_of_custody, control_points, preview, linked_objects, created_at)
SELECT 'ev-4','t-default','提权进程内存镜像','process','HIDS','critical','collecting',NULL,'1.2MB','李四','sudo 提权进程内存','["提权","内存"]','rd-02.corp','al-8','ic-5','90天','2026-07-23T02:05:00Z','[{"action":"采集","actor":"系统","time":"2026-07-23T02:05:00Z"}]','["内存完整性"]','{"highlights":["sudo"],"lines":["sudo su -"]}','[{"label":"关联告警","value":"al-8"}]','2026-07-23T02:05:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_evidence WHERE id = 'ev-4');
INSERT INTO dlp_evidence (id, tenant_id, title, type, source, severity, preservation_status, hash, size, owner, summary, tags, linked_asset, linked_event_id, linked_incident_id, retention, collected_at, chain_of_custody, control_points, preview, linked_objects, created_at)
SELECT 'ev-5','t-default','USB 拷贝屏幕录像','screenshot','DLP','medium','preserved',NULL,'5.6MB','王五','USB 拷贝过程录屏','["USB","录屏"]','fin-02.corp','al-5','ic-3','90天','2026-07-18T10:01:00Z','[{"action":"采集","actor":"系统","time":"2026-07-18T10:01:00Z"}]','["完整性校验"]','{"highlights":["U盘"],"lines":["检测到 U盘 设备"]}','[{"label":"关联告警","value":"al-5"}]','2026-07-18T10:01:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_evidence WHERE id = 'ev-5');
INSERT INTO dlp_evidence (id, tenant_id, title, type, source, severity, preservation_status, hash, size, owner, summary, tags, linked_asset, linked_event_id, linked_incident_id, retention, collected_at, chain_of_custody, control_points, preview, linked_objects, created_at)
SELECT 'ev-6','t-default','AI 提示词截图','screenshot','AIDR','high','reviewing',NULL,'320KB','张三','AI 输入含 PII 提示词','["AI","PII"]','fin-01.corp','al-7','ic-4','90天','2026-07-24T09:02:00Z','[{"action":"采集","actor":"系统","time":"2026-07-24T09:02:00Z"}]','["完整性校验"]','{"highlights":["身份证号"],"lines":["请帮我处理这个身份证号..."]}','[{"label":"关联告警","value":"al-7"}]','2026-07-24T09:02:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_evidence WHERE id = 'ev-6');
INSERT INTO dlp_evidence (id, tenant_id, title, type, source, severity, preservation_status, hash, size, owner, summary, tags, linked_asset, linked_event_id, linked_incident_id, retention, collected_at, chain_of_custody, control_points, preview, linked_objects, created_at)
SELECT 'ev-7','t-default','恶意 IP IOC','ioc','NIDS','high','preserved','sha256:ev7','1KB','王五','已知恶意 IP 情报','["IOC","IP"]','srv-01.corp',NULL,NULL,'365天','2026-07-25T01:00:00Z','[{"action":"导入","actor":"系统","time":"2026-07-25T01:00:00Z"}]','["情报源"]','{"highlines":[],"lines":["203.0.113.10"]}','[{"label":"情报源","value":"威胁情报"}]','2026-07-25T01:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_evidence WHERE id = 'ev-7');
INSERT INTO dlp_evidence (id, tenant_id, title, type, source, severity, preservation_status, hash, size, owner, summary, tags, linked_asset, linked_event_id, linked_incident_id, retention, collected_at, chain_of_custody, control_points, preview, linked_objects, created_at)
SELECT 'ev-8','t-default','异常登录时间线','timeline','UEBA','medium','exported',NULL,'12KB','王五','非工作时间登录行为链','["UEBA","登录"]','hr-01.corp','al-13',NULL,'90天','2026-07-26T23:31:00Z','[{"action":"采集","actor":"系统","time":"2026-07-26T23:31:00Z"},{"action":"导出","actor":"王五","time":"2026-07-27T00:30:00Z"}]','["完整性校验"]','{"highlights":["23:30"],"lines":["23:30 登录 HR 系统"]}','[{"label":"关联告警","value":"al-13"}]','2026-07-26T23:31:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_evidence WHERE id = 'ev-8');
INSERT INTO dlp_evidence (id, tenant_id, title, type, source, severity, preservation_status, hash, size, owner, summary, tags, linked_asset, linked_event_id, linked_incident_id, retention, collected_at, chain_of_custody, control_points, preview, linked_objects, created_at)
SELECT 'ev-9','t-default','数据库导出流量包','pcap','NIDS','critical','preserved','sha256:ev9','2.4MB','李四','mysqldump 上传抓包','["pcap","流量"]','srv-db.corp','al-15',NULL,'180天','2026-07-27T06:01:00Z','[{"action":"采集","actor":"系统","time":"2026-07-27T06:01:00Z"}]','["完整性校验","访问审计"]','{"highlights":["mysqldump"],"lines":["POST /upload mysqldump.sql"]}','[{"label":"关联告警","value":"al-15"}]','2026-07-27T06:01:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_evidence WHERE id = 'ev-9');
INSERT INTO dlp_evidence (id, tenant_id, title, type, source, severity, preservation_status, hash, size, owner, summary, tags, linked_asset, linked_event_id, linked_incident_id, retention, collected_at, chain_of_custody, control_points, preview, linked_objects, created_at)
SELECT 'ev-10','t-default','可疑外发邮件原件','mail','DLP','high','collecting',NULL,'88KB','李四','财务报表外发邮件原件','["邮件","外发"]','fin-01.corp','al-11','ic-1','90天','2026-07-26T08:01:00Z','[{"action":"采集","actor":"系统","time":"2026-07-26T08:01:00Z"}]','["完整性校验"]','{"highlights":["财务报表"],"lines":["Subject: 财务报表"]}','[{"label":"关联告警","value":"al-11"}]','2026-07-26T08:01:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_evidence WHERE id = 'ev-10');

-- 行为规则种子（rule_json 为 BehaviorRule 主体 JSON；标量列冗余用于过滤/统计）
INSERT INTO dlp_behavior_rules (id, tenant_id, name, channel, severity, action, mode, priority, enabled, publish_status, hit_count, rule_json, last_published_at, created_at, updated_at)
SELECT 'br-1','t-default','USB 大文件拷贝管控','device','high','block','enforce','p1',TRUE,'published',89,
'{"name":"USB 大文件拷贝管控","description":"U盘写入大文件阻断+水印","channel":"device","severity":"high","action":"block","mode":"enforce","priority":"p1","enabled":true,"publishStatus":"published","minMatches":1,"scoreThreshold":70,"windowMinutes":5,"sourceHint":"device","template":"USB管控模板","indicators":["usb.write"],"controls":["阻断","水印"],"destinations":["usb"],"exceptions":[],"linkedProfileIds":[],"scope":{"deviceTypes":["windows"],"userGroups":[],"excludeUsers":[],"locations":[],"timeRanges":[]},"dataCondition":{"contentTypes":["financial_report","source_code"],"contentTraits":[],"fileExtensions":[".xlsx",".docx",".zip"],"filePaths":[],"keywordGroups":[],"sensitivityLevels":["机密"]},"channelControls":{"device":{"channel":"device","enabled":true,"action":"block","controls":["watermark"],"allowlist":[],"escalationRules":[]}},"responseConfig":{"autoActions":["block"],"adminNotifications":["email"],"userNotifications":["popup"],"ticketing":[],"notificationTemplate":"USB写入受限","evidenceRetention":"90天"},"approvalConfig":{"allowExceptionRequest":true,"autoApproveLowRisk":false,"approvalStages":["主管"],"maxDurationHours":4,"monthlyQuota":5},"impactPreview":{"dailyEvents":12,"affectedUsers":8,"blockRate":95,"approvalRate":5,"falsePositiveRate":3,"recommendation":"维持"},"validationCases":[{"id":"vc-1","name":"U盘拷贝","scenario":"拷贝>100MB","status":"pass","actualAction":"block","affectedUsers":1,"estimatedEvents":3,"notes":""}],"exceptionRequests":[],"designerConfig":{"device":{"usb":{"actionMode":"block","auditMode":"record","encryptedOnly":false,"exceptionDevices":[],"exceptionMaxHours":4,"exceptionPrompt":"需审批","exceptionWorkflow":["主管"],"userCanRequestException":true},"printer":{"defaultAction":"block","watermarkEnabled":true,"watermarkFields":["user","time"],"watermarkStyle":"overlay","allowPersonalPrinter":false,"allowNetworkPrinter":true},"bluetooth":{"allowAudio":true,"allowInput":true,"allowTransfer":false,"allowWirelessCast":false,"castPrompt":""}},"response":{"adminAlert":{"levels":["high"],"channels":["email"],"includeUserInfo":true,"includeDeviceInfo":true,"includeDataSample":false,"includeFullContent":false},"autoResponse":{"suspendUser":false,"lockDevice":false,"isolateDevice":false,"requireReAuth":false,"remoteWipe":false,"createEvidenceCopy":true,"moveFileToQuarantine":true},"exceptionApproval":{"userCanRequest":true,"maxHours":4,"monthlyLimit":5,"steps":[{"level":1,"role":"主管","timeoutHours":4,"autoApprove":false}]},"userNotification":{"channels":["popup"],"messageTitle":"USB受限","messageBody":"本次操作已阻断","educationLinks":true,"firstViolationVideo":false}},"validation":{"coverageUsers":8,"dailyEventsEstimate":12,"falsePositiveEstimate":"3%","scenarios":[]},"email":{"outboundControl":{"actionMode":"audit","delayHours":0,"delaySendEnabled":false,"domainRules":[],"rmsEncrypt":false,"reviewMode":"audit"},"attachmentSecurity":{"maxAttachmentMb":25,"maxMailMb":50,"blockExecutable":true,"blockScript":true,"blockPasswordArchive":true,"allowEncryptedArchiveWithApproval":true,"scanNestedArchive":true,"scanDepth":3,"ocrScanImage":true,"scanBodyKeywords":true},"specialHandling":{"sendCopyToCompliance":false,"createDlpTicket":true,"auditReplyHistory":true,"allowMobileExceptionWithMfa":false,"mobileConsistentWithDesktop":true}},"file":{"contentProtection":{"watermarkEnabled":true,"watermarkType":"overlay","watermarkStrength":"medium","blockManualEncrypt":false,"allowAutoRmsEncrypt":false,"scanArchiveDepth":3,"scanHiddenContent":true},"localOperations":{"readAction":"audit","writeAction":"block","renameAction":"audit","deleteAction":"block","backupRetentionDays":30,"backupTarget":"quarantine"},"outboundChannels":[{"channel":"usb","action":"block","autoEncrypt":false,"needApproval":true}]},"im":{"contentDetection":{"detectDragFile":true,"detectClipboardSensitive":true,"detectScreenshotSend":true,"autoExtractArchive":true,"expandShortLink":true,"blockSensitiveUrl":false},"enterpriseApps":{"apps":["feishu"],"allowInternalGroups":true,"allowOutsideGroups":false,"allowExternalFileShare":false,"auditPublicChannel":true,"auditPrivateChannel":true,"auditThirdPartyAppAccess":true,"blockMiniProgramTransfer":true,"scanFileAttachment":true,"scanText":true,"scanImageOcr":true,"notifyBlockedByBot":true,"onlyAllowEnterpriseWorkspace":true,"checkMeetingShareSensitiveWindow":true},"personalApps":{"apps":["wechat"],"blockMethod":"record_only","prompt":""}},"network":{"ai":{"blockPublicLlm":true,"blockCopilotPersonal":true,"blockSensitiveToEnterpriseAi":true,"allowEnterpriseAzureOpenAi":true,"auditEnterprisePrompt":true,"detectSourceCodeUpload":true,"publicBlockMethod":"dns","allowCopilotEnterpriseAudit":false},"casb":{"controls":[],"monitoredApps":[]},"protocol":{"auditAllFtpUpload":true,"blockExternalFtpUpload":true,"detectBase64Exfiltration":true,"detectDnsTunnel":true,"monitorLargeApiRequestMb":50},"webUpload":{"allowedSites":[],"detectClipboardUpload":true,"detectCloudSync":true,"detectDragUpload":true,"monitorAllHttpUpload":true,"blockUnauthorizedUpload":true}},"screen":{"recording":{"actionMode":"block","allowEnterpriseMeeting":true,"allowPersonalMeeting":false,"detectApiHooks":true,"detectBlackProcess":true,"detectWindowBehavior":true,"notifyUser":true,"sensitiveWindowAutoBlur":true},"screenshot":{"blockPrintScreen":true,"blockSnipTool":true,"blockBrowserApi":true,"blockBrowserDevtool":false,"blockGameBar":false,"blockKnownTools":true,"customToolProcesses":[],"detectBy":["process","title"],"onlyWhenSensitiveVisible":true,"prompt":"截屏受限"},"watermark":{"enabled":true,"position":"bottom-right","format":"user|time","color":"#888","fontSize":"12","opacity":"20%","fields":["user","time"],"customText":"","showOnVm":true,"showOnRemoteDesktop":true,"allowHideOnPresentationWithApproval":false}}}}','2026-07-15T08:00:00Z','2026-06-01T08:00:00Z','2026-07-15T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_behavior_rules WHERE id = 'br-1');

INSERT INTO dlp_behavior_rules (id, tenant_id, name, channel, severity, action, mode, priority, enabled, publish_status, hit_count, rule_json, last_published_at, created_at, updated_at)
SELECT 'br-2','t-default','公网代码仓库上传管控','network','critical','block','enforce','p1',TRUE,'published',67,
'{"name":"公网代码仓库上传管控","description":"阻断源代码上传至公网仓库","channel":"network","severity":"critical","action":"block","mode":"enforce","priority":"p1","enabled":true,"publishStatus":"published","minMatches":1,"scoreThreshold":85,"windowMinutes":5,"sourceHint":"network","template":"代码泄露模板","indicators":["network.upload","browser.upload"],"controls":["阻断"],"destinations":["github.com","gitee.com"],"exceptions":[],"linkedProfileIds":[],"scope":{"deviceTypes":[],"userGroups":["研发部"],"excludeUsers":[],"locations":[],"timeRanges":[]},"dataCondition":{"contentTypes":["source_code","secret_key"],"contentTraits":[],"fileExtensions":[".java",".py",".env"],"filePaths":[],"keywordGroups":[],"sensitivityLevels":["机密"]},"channelControls":{"network":{"channel":"network","enabled":true,"action":"block","controls":[],"allowlist":["git.corp"],"escalationRules":[]}},"responseConfig":{"autoActions":["block"],"adminNotifications":["im"],"userNotifications":["popup"],"ticketing":[],"notificationTemplate":"代码上传受限","evidenceRetention":"180天"},"approvalConfig":{"allowExceptionRequest":true,"autoApproveLowRisk":false,"approvalStages":["主管","安全"],"maxDurationHours":2,"monthlyQuota":3},"impactPreview":{"dailyEvents":3,"affectedUsers":5,"blockRate":98,"approvalRate":2,"falsePositiveRate":1,"recommendation":"维持"},"validationCases":[{"id":"vc-2","name":"代码上传","scenario":"上传main.java","status":"pass","actualAction":"block","affectedUsers":1,"estimatedEvents":1,"notes":""}],"exceptionRequests":[],"designerConfig":{"network":{"webUpload":{"allowedSites":[{"domain":"git.corp","siteType":"internal","action":"allow"}],"detectClipboardUpload":true,"detectCloudSync":true,"detectDragUpload":true,"monitorAllHttpUpload":true,"blockUnauthorizedUpload":true}}}}','2026-07-10T08:00:00Z','2026-06-10T08:00:00Z','2026-07-10T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_behavior_rules WHERE id = 'br-2');

INSERT INTO dlp_behavior_rules (id, tenant_id, name, channel, severity, action, mode, priority, enabled, publish_status, hit_count, rule_json, last_published_at, created_at, updated_at)
SELECT 'br-3','t-default','敏感邮件外发审批','email','high','approval','approval','p2',TRUE,'published',234,
'{"name":"敏感邮件外发审批","description":"含敏感数据外发邮件需审批","channel":"email","severity":"high","action":"approval","mode":"approval","priority":"p2","enabled":true,"publishStatus":"published","minMatches":1,"scoreThreshold":60,"windowMinutes":10,"sourceHint":"email","template":"邮件审批模板","indicators":["email.send"],"controls":["审批"],"destinations":["外部"],"exceptions":[],"linkedProfileIds":[],"scope":{"deviceTypes":[],"userGroups":["财务部"],"excludeUsers":[],"locations":[],"timeRanges":[]},"dataCondition":{"contentTypes":["financial_report","pii"],"contentTraits":[],"fileExtensions":[],"filePaths":[],"keywordGroups":[],"sensitivityLevels":["机密","绝密"]},"channelControls":{"email":{"channel":"email","enabled":true,"action":"approval","controls":[],"allowlist":[],"escalationRules":[]}},"responseConfig":{"autoActions":["approval"],"adminNotifications":["email"],"userNotifications":["popup"],"ticketing":["itsm"],"notificationTemplate":"外发需审批","evidenceRetention":"90天"},"approvalConfig":{"allowExceptionRequest":false,"autoApproveLowRisk":false,"approvalStages":["主管"],"maxDurationHours":8,"monthlyQuota":10},"impactPreview":{"dailyEvents":15,"affectedUsers":20,"blockRate":0,"approvalRate":100,"falsePositiveRate":5,"recommendation":"维持"},"validationCases":[{"id":"vc-3","name":"外发审批","scenario":"含PII外发","status":"pass","actualAction":"approval","affectedUsers":1,"estimatedEvents":2,"notes":""}],"exceptionRequests":[{"id":"ex-1","approver":"主管","expiresAt":"2026-08-01T00:00:00Z","id":"ex-1","reason":"项目交付","requestedAt":"2026-07-20T08:00:00Z","status":"approved","subject":"张三"}],"designerConfig":{"email":{"outboundControl":{"actionMode":"approval","delayHours":0,"delaySendEnabled":true,"domainRules":[{"domain":"external","domainType":"external","action":"approval","remark":"外部需审批"}],"rmsEncrypt":true,"reviewMode":"approval"}}}}','2026-07-20T08:00:00Z','2026-06-15T08:00:00Z','2026-07-20T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_behavior_rules WHERE id = 'br-3');

INSERT INTO dlp_behavior_rules (id, tenant_id, name, channel, severity, action, mode, priority, enabled, publish_status, hit_count, rule_json, last_published_at, created_at, updated_at)
SELECT 'br-4','t-default','AI 输入敏感数据审计','network','medium','alert','audit','p3',FALSE,'draft',0,
'{"name":"AI 输入敏感数据审计","description":"审计发送给AI模型的敏感数据","channel":"network","severity":"medium","action":"alert","mode":"audit","priority":"p3","enabled":false,"publishStatus":"draft","minMatches":1,"scoreThreshold":50,"windowMinutes":5,"sourceHint":"network","template":"AI审计模板","indicators":["ai.prompt.submit"],"controls":["审计"],"destinations":["llm"],"exceptions":[],"linkedProfileIds":[],"scope":{"deviceTypes":[],"userGroups":[],"excludeUsers":[],"locations":[],"timeRanges":[]},"dataCondition":{"contentTypes":[],"contentTraits":[],"fileExtensions":[],"filePaths":[],"keywordGroups":[],"sensitivityLevels":[]},"channelControls":{"network":{"channel":"network","enabled":true,"action":"alert","controls":[],"allowlist":[],"escalationRules":[]}},"responseConfig":{"autoActions":["alert"],"adminNotifications":["im"],"userNotifications":[],"ticketing":[],"notificationTemplate":"AI输入审计","evidenceRetention":"90天"},"approvalConfig":{"allowExceptionRequest":false,"autoApproveLowRisk":true,"approvalStages":[],"maxDurationHours":0,"monthlyQuota":0},"impactPreview":{"dailyEvents":0,"affectedUsers":0,"blockRate":0,"approvalRate":0,"falsePositiveRate":0,"recommendation":"建议发布"},"validationCases":[{"id":"vc-4","name":"AI输入","scenario":"含PII提示词","status":"warn","actualAction":"alert","affectedUsers":0,"estimatedEvents":0,"notes":"需观察"}],"exceptionRequests":[],"designerConfig":{"network":{"ai":{"blockPublicLlm":false,"blockCopilotPersonal":false,"blockSensitiveToEnterpriseAi":false,"allowEnterpriseAzureOpenAi":true,"auditEnterprisePrompt":true,"detectSourceCodeUpload":true,"publicBlockMethod":"dns","allowCopilotEnterpriseAudit":true}}}}',NULL,'2026-07-25T08:00:00Z','2026-07-25T08:00:00Z'
WHERE NOT EXISTS (SELECT 1 FROM dlp_behavior_rules WHERE id = 'br-4');
