-- EDI DESADV per-shipment export: fix an EMPTY <ShipmentDocumentNo> / <shipment_documentno>.
-- In per-shipment mode (OneDesadvPerShipment=Y) the active format 540428 (EXP_M_InOut_Desadv_V) runs
-- against an M_InOut_Desadv_V master record; migration 5839260 repointed 540428's ShipmentDocumentNo /
-- shipment_documentno lines to EDI_Desadv columns (correct for the aggregated master record, which is
-- what every current customer uses), but ExportHelper reads the mapped column BY NAME via
-- masterPO.get_Value(columnName), and M_InOut_Desadv_V exposes neither ShipmentDocumentNo nor
-- Shipment_DocumentNo (only DocumentNo) -> null -> empty element. Before 5839260 the line read
-- M_InOut_Desadv_V.DocumentNo (the shipment's delivery-note number) and was correct in per-shipment mode;
-- 5839260 introduced this regression (latent: no customer runs per-shipment mode today).
--
-- Fix: expose ShipmentDocumentNo and Shipment_DocumentNo on M_InOut_Desadv_V, both = shipment.documentno
-- (the view is one row per shipment, so the single delivery-note number is correct). get_Value then
-- resolves the name on the per-shipment master record too. NO EXP_FormatLine change: aggregated mode
-- keeps reading EDI_Desadv's string_agg virtual columns, so the aggregated-mode XML is unchanged.
--
-- IDs from idserver.metas.de on 2026-12-10:
--   AD_Column 593987 (M_InOut_Desadv_V.ShipmentDocumentNo, reuses AD_Element 582257 'ShipmentDocumentNo')
--   AD_Column 593988 (M_InOut_Desadv_V.Shipment_DocumentNo, reuses AD_Element 541980 'Shipment_DocumentNo')

-- Change 1: recreate the view with the two columns appended (CREATE OR REPLACE, append-only -> safe for dependents).
create or replace view M_InOut_Desadv_V as
select shipment.m_inout_id as M_InOut_Desadv_ID,
       shipment.m_inout_id,
       shipment.documentno as documentNo,
       desadv.EDI_Desadv_ID,
       desadv.AD_Client_ID,
       desadv.ad_org_id,
       desadv.c_bpartner_id,
       desadv.C_BPartner_Location_ID,
       desadv.Created,
       desadv.CreatedBy,
       desadv.DateOrdered,
       desadv.EDIErrorMsg,
       desadv.EDI_ExportStatus,
       desadv.IsActive,
       desadv.MovementDate,
       desadv.POReference,
       desadv.Processed,
       desadv.Updated,
       desadv.UpdatedBy,
       desadv.Bill_Location_ID,
       desadv.C_Currency_ID,
       desadv.HandOver_Location_ID,
       desadv.Processing,
       desadv.DropShip_BPartner_ID,
       desadv.DropShip_Location_ID,
       desadv.FulfillmentPercent,
       desadv.FulfillmentPercentMin,
       desadv.HandOver_Partner_ID,
       desadv.SumDeliveredInStockingUOM,
       desadv.SumOrderedInStockingUOM,
       desadv.UserFlag,
       desadv.DeliveryViaRule,
       (select CASE WHEN array_length(array_agg(DISTINCT l.invoicableqtybasedon), 1) = 1 THEN (array_agg(DISTINCT l.invoicableqtybasedon))[1] ELSE NULL END from edi_desadvline l where l.edi_desadv_id = desadv.edi_desadv_id) as InvoicableQtyBasedOn,
       shipment.documentno as ShipmentDocumentNo,
       shipment.documentno as Shipment_DocumentNo
from m_inout shipment
         inner join edi_desadv desadv on shipment.edi_desadv_id = desadv.edi_desadv_id;

-- Change 2: register the two view columns as AD_Column on M_InOut_Desadv_V (AD_Table 542414), cloned from
--   the existing string view column EDIErrorMsg (588387). This puts them in POInfo so the PO loads them and
--   ExportHelper.get_Value(columnName) can read them by name.
INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Table_ID,ColumnName,Created,CreatedBy,DDL_NoForeignKey,EntityType,FacetFilterSeqNo,FieldLength,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,PersonalDataCategory,Name,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,Version)
VALUES (0,593987 /*From ID Server*/,582257,0,10,542414,'ShipmentDocumentNo',TO_TIMESTAMP('2026-12-10 10:00:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'N','de.metas.esb.edi',0,255,'Y','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N',0,'NP','Shipment Document No.',0,0,TO_TIMESTAMP('2026-12-10 10:00:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,0)
;

INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Table_ID,ColumnName,Created,CreatedBy,DDL_NoForeignKey,EntityType,FacetFilterSeqNo,FieldLength,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,PersonalDataCategory,Name,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,Version)
VALUES (0,593988 /*From ID Server*/,541980,0,10,542414,'Shipment_DocumentNo',TO_TIMESTAMP('2026-12-10 10:00:01.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'N','de.metas.esb.edi',0,255,'Y','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N',0,'NP','Shipment_DocumentNo',0,0,TO_TIMESTAMP('2026-12-10 10:00:01.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,0)
;

-- Change 3: system-language translation rows for the two new columns, mirroring the EDIErrorMsg sibling (588387, 5726370:188).
INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID, Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y') AND t.AD_Column_ID=593987 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;

INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID, Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y') AND t.AD_Column_ID=593988 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;

-- Revert:
-- DELETE FROM AD_Column_Trl WHERE AD_Column_ID IN (593987, 593988);
-- DELETE FROM AD_Column WHERE AD_Column_ID IN (593987, 593988);
-- (and recreate M_InOut_Desadv_V without the two trailing columns)
