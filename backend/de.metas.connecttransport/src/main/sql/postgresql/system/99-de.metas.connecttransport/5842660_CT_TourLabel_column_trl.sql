-- Connect-Transport (CT): the CT_TourLabel columns of the reused elements DocumentNo, M_Delivery_Planning_ID and C_OrderLine_ID get their
-- names from their element translations (5842630 created their column translations with the column name only). Only these three
-- columns are touched, not the other columns of the core elements.
-- IDs allocated from the central ID server:
--   AD_MigrationScript 5842660 (file prefix)
-- No new AD_* rows.

UPDATE AD_Column_Trl ct
SET Name         = et.Name,
    IsTranslated = et.IsTranslated,
    Updated      = TO_TIMESTAMP('2026-12-28 15:00:01', 'YYYY-MM-DD HH24:MI:SS'),
    UpdatedBy    = 100
FROM AD_Column c,
     AD_Element_Trl et
WHERE ct.AD_Column_ID = c.AD_Column_ID
  AND et.AD_Element_ID = c.AD_Element_ID
  AND et.AD_Language = ct.AD_Language
  AND c.AD_Column_ID IN (594094, 594095, 594096);
