-- Sales invoice window (167), header tab (263): the read-only field "USt-IdNr. Käufer" (C_Invoice.BuyerVATaxID) moves to advanced edit.
-- The value is a snapshot of the master data at completion; it is not needed in the daily view.
-- Placed at the end of the tab's "advanced edit" element group (541214).

UPDATE AD_UI_Element
SET AD_UI_ElementGroup_ID=541214,
    IsAdvancedField='Y',
    SeqNo=120,
    Updated=TO_TIMESTAMP('2026-12-04 16:45:00', 'YYYY-MM-DD HH24:MI:SS'),
    UpdatedBy=100
WHERE AD_UI_Element_ID = 656566
;
