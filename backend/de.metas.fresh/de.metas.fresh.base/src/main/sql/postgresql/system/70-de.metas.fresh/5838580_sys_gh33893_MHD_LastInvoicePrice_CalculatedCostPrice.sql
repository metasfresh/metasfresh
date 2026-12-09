-- me03#33893 MHD Liste: the 3 price columns show the same values as the product window.
--   Letzter EK (LastCostPrice)              -> getLastInvoicePrice: last completed vendor invoice price (new function)
--   Standard EK (AverageCostPrice)          -> unchanged (cost of the schema's costing method)
--   kalk. Einstandspreis (CalculatedCostPrice) -> M_Product.SeedCost (new column)
-- The HU_MHD_Report process exports HU_MHD_V with IsTranslateExcelHeaders='Y', so the Excel header of the new
-- column comes from the AD_Element with ColumnName='CalculatedCostPrice' (reusing SeedCost would print "Saatgutkosten").

-- AD_Element 585661 (CalculatedCostPrice / "kalk. Einstandspreis"), from idserver.metas.de
INSERT INTO AD_Element (AD_Client_ID,AD_Element_ID,AD_Org_ID,ColumnName,Created,CreatedBy,EntityType,IsActive,Name,PrintName,Updated,UpdatedBy)
VALUES (0,585661 /*From ID Server*/,0,'CalculatedCostPrice',TO_TIMESTAMP('2026-12-04 10:00:00.100000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'D','Y','kalk. Einstandspreis','kalk. Einstandspreis',TO_TIMESTAMP('2026-12-04 10:00:00.100000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- Seed AD_Element_Trl rows for all active system languages (copies the German base text)
INSERT INTO AD_Element_Trl (AD_Language,AD_Element_ID, CommitWarning,Description,Help,Name,PO_Description,PO_Help,PO_Name,PO_PrintName,PrintName,WEBUI_NameBrowse,WEBUI_NameNew,WEBUI_NameNewBreadcrumb, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Element_ID, t.CommitWarning,t.Description,t.Help,t.Name,t.PO_Description,t.PO_Help,t.PO_Name,t.PO_PrintName,t.PrintName,t.WEBUI_NameBrowse,t.WEBUI_NameNew,t.WEBUI_NameNewBreadcrumb, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Element t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Element_ID=585661 AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID)
;

-- English override
UPDATE AD_Element_Trl SET IsTranslated='Y', Name='Calculated Cost Price', PrintName='Calculated Cost Price',Updated=TO_TIMESTAMP('2026-12-04 10:00:12.100000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=585661 AND AD_Language='en_US'
;

-- Sync base row from the base-language translation (no-op when the base language is not en_US)
UPDATE AD_Element base SET Name=trl.Name, PrintName=trl.PrintName, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='en_US' AND trl.AD_Language=getBaseLanguage()
;

-- Cascade the translation to any dependent TRL tables
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585661,'en_US')
;

-- Source DDL: backend/de.metas.fresh/de.metas.fresh.base/src/main/sql/postgresql/ddl/functions/getLastInvoicePrice.sql
DROP FUNCTION IF EXISTS getLastInvoicePrice(numeric)
;

/*
 * Function: getLastInvoicePrice
 * Purpose : "Letzter EK" of the MHD Liste report (me03#33893): the purchase price of the most recent
 *           completed/closed vendor invoice line (DocBaseType API) of a product, converted into the
 *           currency of the primary (client-level) accounting schema at the invoice date.
 *           Same logic as the product window field "Letzter EK" (tf201 getLastInvoicePrice_ByProduct),
 *           so report and product master show the same value.
 * Notes   : - driven by the invoice line: invoices without a linked receipt count as well;
 *           - vendor credit memos (APC) are ignored;
 *           - no org filter: the last vendor invoice of the client wins;
 *           - no fallback: NULL when the product has no vendor invoice (unlike getLastCostPrice,
 *             which reads purchase orders and falls back to M_Product.SeedCost).
 */
CREATE OR REPLACE FUNCTION getLastInvoicePrice(IN p_M_Product_ID numeric)
    RETURNS numeric
    LANGUAGE sql
    STABLE
AS
$$
WITH acct_currency AS (SELECT acs.C_Currency_ID, acs.AD_Client_ID, acs.AD_Org_ID
                       FROM C_AcctSchema acs
                       WHERE acs.IsActive = 'Y'
                       ORDER BY acs.AD_Org_ID
                       LIMIT 1)
SELECT currencyConvert(il.PriceActual,
                       inv.C_Currency_ID,
                       ac.C_Currency_ID,
                       inv.DateInvoiced,
                       NULL,
                       ac.AD_Client_ID,
                       ac.AD_Org_ID)
FROM C_InvoiceLine il
         INNER JOIN C_Invoice inv ON inv.C_Invoice_ID = il.C_Invoice_ID
    AND inv.IsSOTrx = 'N'
    AND inv.DocStatus IN ('CO', 'CL')
    AND inv.IsActive = 'Y'
         INNER JOIN C_DocType dt ON dt.C_DocType_ID = inv.C_DocTypeTarget_ID
    AND dt.DocBaseType = 'API'
         CROSS JOIN acct_currency ac
WHERE il.M_Product_ID = p_M_Product_ID
  AND il.IsActive = 'Y'
ORDER BY inv.DateInvoiced DESC, il.C_InvoiceLine_ID DESC
LIMIT 1
$$
;

-- Source DDL: backend/de.metas.fresh/de.metas.fresh.base/src/main/sql/postgresql/ddl/views/HU_MHD_V.sql
DROP VIEW IF EXISTS de_metas_endcustomer_fresh_reports.HU_MHD_V
;

CREATE VIEW de_metas_endcustomer_fresh_reports.HU_MHD_V
            (HU_UnitType,
             M_HU_ID,
             PackingInstruction,
             Product,
             Vendor,
             Origin,
             ExternalProductCode,
             ProductNo,
             HUStatus,
             LU_Quantity,
             TU_CU_Quantity,
             StorageLocation,
             LotNumber,
             SupplierLotNumber,
             MHD,
             SourceReleaseStatus,
             LastCostPrice,
             AverageCostPrice,
             CalculatedCostPrice)
AS
WITH foo AS (SELECT CASE
                        WHEN hu_p1.m_hu_id IS NOT NULL AND hu_p2.m_hu_id IS NULL THEN 'TU'
                        WHEN hu_p1.m_hu_id IS NULL AND piv.hu_unittype = 'V'     THEN 'CU'
                                                                                 ELSE piv.hu_unittype
                    END                       AS hu_unittype,
                    hu.m_hu_id                AS m_hu_id,
                    CASE
                        WHEN hui.itemtype = 'HA' AND hui.qty <> 0 THEN CONCAT(hui.qty::text, ' ', hupii1_included.name, ' x ', ROUND(hus.qty / hui.qty, stockuom.stdprecision), ' ', stockuom.uomsymbol)
                        WHEN hui.itemtype = 'HA'                  THEN CONCAT(hui.qty::text, ' ', hupii1_included.name)
                        WHEN piv.hu_unittype = 'TU'               THEN CONCAT(piv.name, ' x ', ROUND(hus.qty, stockuom.stdprecision), ' ', stockuom.uomsymbol)
                                                                  ELSE piv.name
                    END                       AS PackingInstruction,
                    mp.name                   AS product,
                    bpvendor.name             AS Vendor,
                    origin.value              AS Origin,
                    mp.externalid             AS ExternalProductCode,
                    mp.value                  AS ProductNo,
                    hustatus.name             AS HUStatus,
                    CASE
                        WHEN piv.hu_unittype = 'LU' THEN hus.qty::text
                                                    ELSE ''
                    END                       AS LU_Quantity,
                    CASE
                        WHEN piv.hu_unittype = 'LU' THEN ''
                                                    ELSE hus.qty::text
                    END                       AS TU_CU_Quantity,
                    huloc.value               AS StorageLocation,
                    charge.value              AS LotNumber,
                    charge_vendor.value       AS SupplierLotNumber,
                    mhd.valuedate::date       AS MHD,
                    hulu_clearancestatus.name AS SourceReleaseStatus,
                    mp.m_product_id           AS m_product_id,
                    mp.SeedCost               AS SeedCost,
                    hu.ad_client_id           AS ad_client_id,
                    hu.ad_org_id              AS ad_org_id,
                    hu.m_hu_item_parent_id,
                    CASE
                        WHEN hu_p2.m_hu_id IS NOT NULL THEN hu_p2.m_hu_id * 100 + 2
                        WHEN hu_p1.m_hu_id IS NOT NULL THEN hu_p1.m_hu_id * 100 + 1
                                                       ELSE hu.m_hu_id * 100
                    END                       AS order_no
             FROM m_hu hu
                      LEFT JOIN m_hu_pi_version piv ON hu.m_hu_pi_version_id = piv.m_hu_pi_version_id
                      LEFT JOIN m_hu_storage hus ON hu.m_hu_id = hus.m_hu_id
                      LEFT JOIN m_locator huloc ON hu.m_locator_id = huloc.m_locator_id
                      LEFT JOIN m_product mp ON hus.m_product_id = mp.m_product_id
                      LEFT JOIN c_uom stockuom ON stockuom.c_uom_id = mp.c_uom_id
                      LEFT JOIN ad_ref_list hustatus
                                ON hustatus.ad_reference_id = 540478::numeric AND hustatus.value::bpchar = hu.hustatus
                      LEFT JOIN ad_ref_list hulu_clearancestatus ON hulu_clearancestatus.ad_reference_id = 541540::numeric AND
                                                                    hulu_clearancestatus.value::text = hu.clearancestatus::text
                      LEFT JOIN m_hu_attribute charge ON charge.m_hu_id = hu.m_hu_id AND charge.m_attribute_id = 1000017::numeric
                      LEFT JOIN m_hu_attribute mhd ON mhd.m_hu_id = hu.m_hu_id AND mhd.m_attribute_id = 540020::numeric
                      LEFT JOIN m_hu_attribute charge_vendor ON charge_vendor.value NOT IN ('0', '0.000') AND charge_vendor.m_hu_id = hu.m_hu_id AND charge_vendor.m_attribute_id = 1000029::numeric
                      LEFT JOIN m_hu_attribute vendor ON vendor.value NOT IN ('0', '0.000') AND vendor.m_hu_id = hu.m_hu_id AND vendor.m_attribute_id = 540017::numeric --Unterlieferant
                      LEFT JOIN m_hu_attribute origin ON origin.value NOT IN ('0', '0.000') AND origin.m_hu_id = hu.m_hu_id AND origin.m_attribute_id = 1000001::numeric --Herkunft
                      LEFT JOIN c_bpartner bpvendor ON bpvendor.c_bpartner_id = vendor.valuenumber
                      LEFT JOIN m_hu_item hui ON hui.m_hu_item_id = hu.m_hu_item_parent_id
                      LEFT JOIN m_hu hu_p1 ON hu_p1.m_hu_id = hui.m_hu_id
                      LEFT JOIN m_hu_pi_version piv_p1 ON hu_p1.m_hu_pi_version_id = piv_p1.m_hu_pi_version_id
                      LEFT JOIN m_hu_item hui_p1 ON hui_p1.m_hu_item_id = hu_p1.m_hu_item_parent_id
                      LEFT JOIN m_hu_pi_item hupii1 ON hui.m_hu_pi_item_id = hupii1.m_hu_pi_item_id
                      LEFT JOIN m_hu_pi hupii1_included ON hupii1.included_hu_pi_id = hupii1_included.m_hu_pi_id
                      LEFT JOIN m_hu hu_p2 ON hu_p2.m_hu_id = hui_p1.m_hu_id
             WHERE TRUE
               AND hu.hustatus = 'A'::bpchar
               AND NOT (hu_p2.m_hu_id IS NOT NULL AND piv.hu_unittype = 'V') --exclude cu if below lu-tu
               AND NOT (hu_p1.m_hu_id IS NOT NULL AND piv.hu_unittype = 'V' AND piv_p1.hu_unittype = 'TU') --exclude cu if below tu
    --AND piv.name::text <> 'No Packing Item'::text
)
SELECT foo.hu_unittype,
       foo.m_hu_id::text,
       foo.PackingInstruction,
       foo.product,
       foo.Vendor,
       foo.Origin,
       foo.ExternalProductCode,
       foo.ProductNo,
       foo.HUStatus,
       foo.LU_Quantity,
       foo.TU_CU_Quantity,
       foo.StorageLocation,
       foo.LotNumber,
       foo.SupplierLotNumber,
       foo.MHD,
       foo.SourceReleaseStatus,
       -- Letzter EK: last completed vendor invoice price, as the product window "Letzter EK" (no fallback), DE-formatted
       REPLACE(TO_CHAR(ROUND(getLastInvoicePrice(foo.m_product_id), 2), 'FM999999990.00'), '.', ',')                            AS LastCostPrice,
       -- Standard EK: maintained cost under the accounting schema's costing method (schema resolved per client+org), DE-formatted
       REPLACE(TO_CHAR(ROUND(getAverageCostPrice(foo.m_product_id, foo.ad_client_id, foo.ad_org_id), 2), 'FM999999990.00'), '.', ',') AS AverageCostPrice,
       -- kalk. Einstandspreis: M_Product.SeedCost, as the product window "kalk. Einstandspreis", DE-formatted
       REPLACE(TO_CHAR(ROUND(foo.SeedCost, 2), 'FM999999990.00'), '.', ',')                                                      AS CalculatedCostPrice
FROM foo
ORDER BY order_no
;
