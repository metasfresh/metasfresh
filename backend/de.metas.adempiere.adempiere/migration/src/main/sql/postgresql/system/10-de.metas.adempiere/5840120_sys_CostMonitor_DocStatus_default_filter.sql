-- "Kostenüberwachung Fertigung" (AD_Window 542175, AD_Tab 549352): completed orders by default, closed ones on demand.
--
-- The tab no longer hard-codes DocStatus='CO'. Instead its DocStatus filter defaults to "Fertiggestellt" (CO) and can be changed
-- or cleared, so a closed order - and «Wieder öffnen» on it - is reachable from this window too. A cleared filter lists orders
-- of every status, drafts included.
--
-- The filter compares with equals: AD_Column PP_Order.DocStatus has FilterOperator='E'.
--
-- The default is set on the AD_Field (IsOverrideFilterDefaultValue + FilterDefaultValue), i.e. for this tab only; the
-- AD_Column-level FilterDefaultValue is shared by every window showing PP_Order and stays untouched.

UPDATE AD_Tab SET WhereClause=NULL,
                  Updated=TO_TIMESTAMP('2026-12-14 18:40:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Tab_ID=549352
;

UPDATE AD_Field SET IsOverrideFilterDefaultValue='Y', FilterDefaultValue='CO',
                    Updated=TO_TIMESTAMP('2026-12-14 18:40:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Field_ID=781760 /* DocStatus */
;
