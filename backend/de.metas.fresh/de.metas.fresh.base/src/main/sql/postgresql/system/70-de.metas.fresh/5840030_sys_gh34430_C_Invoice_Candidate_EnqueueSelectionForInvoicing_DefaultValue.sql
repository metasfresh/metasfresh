-- 2026-12-14T09:04:00.000Z

-- Full backup of AD_DefaultValue
SELECT backup_table('AD_DefaultValue')
;

-- Values to inherit from customer repos (directly set on AD_Process_Para or existing AD_DefaultValue entries)
DROP TABLE IF EXISTS backup.gh34430_inherited_defaults
;

CREATE TABLE IF NOT EXISTS backup.gh34430_inherited_defaults AS
WITH paras AS (SELECT pp.AD_Process_Para_ID
               FROM AD_Process_Para pp
                        JOIN AD_Process p ON p.AD_Process_ID = pp.AD_Process_ID
               WHERE p.Value = 'C_Invoice_Candidate_EnqueueSelectionForInvoicing'),
     direct AS (SELECT pp.AD_Process_Para_ID, pp.DefaultValue
                FROM AD_Process_Para pp
                         JOIN paras USING (AD_Process_Para_ID)
                WHERE NULLIF(TRIM(pp.DefaultValue), '') IS NOT NULL
                  AND pp.DefaultValue NOT ILIKE '%getDefaultValue_ProcessPara%'),
     existing AS (SELECT DISTINCT ON (dv.AD_Process_Para_ID) dv.AD_Process_Para_ID, dv.DefaultValue, dv.AD_DefaultValue_ID
                  FROM AD_DefaultValue dv
                           JOIN paras USING (AD_Process_Para_ID)
                  WHERE dv.IsActive = 'Y'
                  ORDER BY dv.AD_Process_Para_ID, dv.AD_Client_ID DESC, dv.AD_Org_ID DESC, dv.Updated DESC)
SELECT p.AD_Process_Para_ID,
       CASE WHEN d.AD_Process_Para_ID IS NOT NULL THEN d.DefaultValue ELSE e.DefaultValue END AS DefaultValue,
       CASE
           WHEN d.AD_Process_Para_ID IS NOT NULL THEN 'AD_Process_Para.DefaultValue'
                                                 ELSE 'AD_DefaultValue_ID=' || e.AD_DefaultValue_ID
       END                                                                                    AS InheritedFrom
FROM paras p
         LEFT JOIN direct d USING (AD_Process_Para_ID)
         LEFT JOIN existing e USING (AD_Process_Para_ID)
WHERE d.AD_Process_Para_ID IS NOT NULL
   OR e.AD_Process_Para_ID IS NOT NULL
;

-- Delete all existing AD_DefaultValue entries for the parameters of the process (standard + extra customer entries)
DELETE
FROM AD_DefaultValue dv
    USING AD_Process_Para pp
        JOIN AD_Process p ON p.AD_Process_ID = pp.AD_Process_ID
WHERE dv.AD_Process_Para_ID = pp.AD_Process_Para_ID
  AND p.Value = 'C_Invoice_Candidate_EnqueueSelectionForInvoicing'
;

-- Create one AD_DefaultValue entry per parameter: inherited value first, otherwise the new default
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID,
                             AD_Client_ID,
                             AD_Org_ID,
                             IsActive,
                             Created,
                             CreatedBy,
                             Updated,
                             UpdatedBy,
                             AD_Table_ID,
                             AD_Column_ID,
                             AD_Window_ID,
                             AD_Field_ID,
                             AD_Process_ID,
                             AD_Process_Para_ID,
                             Name,
                             Description,
                             DefaultValue)
SELECT NEXTVAL('ad_defaultvalue_seq'),
       0,
       0,
       'Y',
       TO_TIMESTAMP('2026-12-15 09:28:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'),
       100,
       TO_TIMESTAMP('2026-12-15 09:28:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'),
       100,
       NULL,
       NULL,
       NULL,
       NULL,
       pp.AD_Process_ID,
       pp.AD_Process_Para_ID,
       p.Value || '.' || pp.ColumnName,
       'Parameter for Process: ' || p.Name,
       COALESCE(i.DefaultValue,
                CASE
                    WHEN pp.AD_Reference_ID = 20                                       THEN 'N' -- Yes/No
                    WHEN pp.AD_Reference_ID IN (15, 16) AND pp.ColumnName LIKE 'Date%' THEN '@#Date@' -- document dates
                END)
FROM AD_Process_Para pp
         JOIN AD_Process p ON p.AD_Process_ID = pp.AD_Process_ID
         LEFT JOIN backup.gh34430_inherited_defaults i ON i.AD_Process_Para_ID = pp.AD_Process_Para_ID
WHERE p.Value = 'C_Invoice_Candidate_EnqueueSelectionForInvoicing'
ORDER BY pp.SeqNo
;

-- Point each parameter to its AD_DefaultValue entry
UPDATE AD_Process_Para pp
SET DefaultValue = '@SQL=SELECT getDefaultValue_ProcessPara(p_AD_Process_Para_ID => ' || pp.AD_Process_Para_ID || ')',
    Updated      = TO_TIMESTAMP('2026-12-15 09:28:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'),
    UpdatedBy    = 100
FROM AD_Process p
WHERE p.AD_Process_ID = pp.AD_Process_ID
  AND p.Value = 'C_Invoice_Candidate_EnqueueSelectionForInvoicing'
;
