-- 2026-12-14T09:04:00.000Z
-- Default values for process C_Invoice_Candidate_EnqueueSelectionForInvoicing (AD_Process_ID=540304)
DELETE FROM AD_DefaultValue
WHERE AD_DefaultValue_ID IN (540018, 540019, 540020, 540021, 540022, 540023, 540024, 1003467, 1003534, 1003588, 1003580, 1003639)
;

-- 2026-12-04T08:42:41.000Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (540018, 0, 0, 'Y', TO_TIMESTAMP('2026-12-04 08:42:41.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, TO_TIMESTAMP('2026-12-04 08:42:41.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, NULL, NULL, NULL, NULL, 540304, 543206, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.IsPartialInvoice', 'Parameter for Process: Auswahl Fakturieren', 'N')
;

-- 2026-12-14T09:04:00.000Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (540019, 0, 0, 'Y', TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, NULL, NULL, NULL, NULL, 540304, 543098, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.IsDeliveryDateAsInvoiceDate', 'Parameter for Process: Auswahl Fakturieren', 'Y')
;

-- 2026-12-14T09:04:00.000Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (540020, 0, 0, 'Y', TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, NULL, NULL, NULL, NULL, 540304, 543195, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.IsInvoiceManualRule', 'Parameter for Process: Auswahl Fakturieren', 'N')
;

-- 2026-12-14T09:04:00.000Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (540021, 0, 0, 'Y', TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, NULL, NULL, NULL, NULL, 540304, 542548, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.OverrideDueDate', 'Parameter for Process: Auswahl Fakturieren', NULL)
;

-- 2026-12-14T09:04:00.000Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (540022, 0, 0, 'Y', TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, NULL, NULL, NULL, NULL, 540304, 540610, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.POReference', 'Parameter for Process: Auswahl Fakturieren', NULL)
;

-- 2026-12-14T09:04:00.000Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (540023, 0, 0, 'Y', TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, NULL, NULL, NULL, NULL, 540304, 540424, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.DateInvoiced', 'Parameter for Process: Auswahl Fakturieren', '@#Date@')
;

-- 2026-12-14T09:04:00.000Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (540024, 0, 0, 'Y', TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, TO_TIMESTAMP('2026-12-14 10:04:00.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, NULL, NULL, NULL, NULL, 540304, 540640, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.DateAcct', 'Parameter for Process: Auswahl Fakturieren', '@#Date@')
;

-- 2026-01-20T14:56:23.302Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (1003467, 0, 0, 'Y', TO_TIMESTAMP('2026-01-20 15:56:23.302222', 'YYYY-MM-DD HH24:MI:SS.US'), 99, TO_TIMESTAMP('2026-01-20 15:56:23.302222', 'YYYY-MM-DD HH24:MI:SS.US'), 99, NULL, NULL, NULL, NULL, 540304, 542337, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.IsCompleteInvoices', 'Parameter for Process: Auswahl Fakturieren', 'Y')
;

-- 2026-01-20T14:56:23.302Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (1003534, 0, 0, 'Y', TO_TIMESTAMP('2026-01-20 15:56:23.302222', 'YYYY-MM-DD HH24:MI:SS.US'), 99, TO_TIMESTAMP('2026-01-20 15:56:23.302222', 'YYYY-MM-DD HH24:MI:SS.US'), 99, NULL, NULL, NULL, NULL, 540304, 540413, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.IgnoreInvoiceSchedule', 'Parameter for Process: Auswahl Fakturieren', 'N')
;

-- 2026-01-20T14:56:23.302Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (1003588, 0, 0, 'Y', TO_TIMESTAMP('2026-01-20 15:56:23.302222', 'YYYY-MM-DD HH24:MI:SS.US'), 99, TO_TIMESTAMP('2026-01-20 15:56:23.302222', 'YYYY-MM-DD HH24:MI:SS.US'), 99, NULL, NULL, NULL, NULL, 540304, 540653, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.Check_NetAmtToInvoice', 'Parameter for Process: Auswahl Fakturieren', '0')
;

-- 2026-12-04T08:42:41.000Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (1003580, 0, 0, 'Y', TO_TIMESTAMP('2026-01-20 15:56:23.302222', 'YYYY-MM-DD HH24:MI:SS.US'), 99, TO_TIMESTAMP('2026-12-04 08:42:41.000000', 'YYYY-MM-DD HH24:MI:SS.US'), 100, NULL, NULL, NULL, NULL, 540304, 541615, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.IsUpdateLocationAndContactForInvoice', 'Parameter for Process: Auswahl Fakturieren', 'Y')
;

-- 2026-01-20T14:56:23.302Z
INSERT INTO AD_DefaultValue (AD_DefaultValue_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Column_ID, AD_Window_ID, AD_Field_ID, AD_Process_ID, AD_Process_Para_ID, Name, Description, DefaultValue)
VALUES (1003639, 0, 0, 'Y', TO_TIMESTAMP('2026-01-20 15:56:23.302222', 'YYYY-MM-DD HH24:MI:SS.US'), 99, TO_TIMESTAMP('2026-01-20 15:56:23.302222', 'YYYY-MM-DD HH24:MI:SS.US'), 99, NULL, NULL, NULL, NULL, 540304, 540589, 'C_Invoice_Candidate_EnqueueSelectionForInvoicing.OnlyApprovedForInvoicing', 'Parameter for Process: Auswahl Fakturieren', 'N')
;
