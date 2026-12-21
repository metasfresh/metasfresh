-- PP_Order.CostDifference (AD_Column 592970) and PP_Order.HasCostDifference (AD_Column 593510): include the
-- co-product residuals, so that a co-product received below its carve shows up as a cost difference.
--
-- Both columns stay the negation of the residual the post-calculation posts, i.e.
-- cumulatedamt - postcalculationamt (sign convention unchanged). The residual of the cost distribution
-- covers the main product (MR) and the co-products (CO); by-products are not part of it, so they stay out.
-- Same schema / material cost element filter as before.
--
-- CostDifference = sum of the residuals of the MR and CO rows.
-- HasCostDifference = Y when any MR or CO row carries a residual other than zero (a main and a co-product
-- residual that cancel each other out still read Y).

UPDATE AD_Column SET ColumnSQL=
'(coalesce((select sum(oc.cumulatedamt - oc.postcalculationamt)
   from pp_order_cost oc
   join c_acctschema acs on acs.c_acctschema_id = oc.c_acctschema_id
    and acs.c_acctschema_id = (select ci.c_acctschema1_id from ad_clientinfo ci where ci.ad_client_id = PP_Order.AD_Client_ID)
   join m_costelement ce on ce.m_costelement_id = oc.m_costelement_id
    and ce.costingmethod = acs.costingmethod
    and ce.costelementtype = ''M''
    and ce.isactive = ''Y''
   where oc.pp_order_id = PP_Order.PP_Order_ID
     and oc.pp_order_cost_trxtype in (''MR'', ''CO'')), 0))',
    Updated=TO_TIMESTAMP('2026-12-18 10:40:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Column_ID=592970
;

UPDATE AD_Column SET ColumnSQL=
'(CASE WHEN exists(select 1
   from pp_order_cost oc
   join c_acctschema acs on acs.c_acctschema_id = oc.c_acctschema_id
    and acs.c_acctschema_id = (select ci.c_acctschema1_id from ad_clientinfo ci where ci.ad_client_id = PP_Order.AD_Client_ID)
   join m_costelement ce on ce.m_costelement_id = oc.m_costelement_id
    and ce.costingmethod = acs.costingmethod
    and ce.costelementtype = ''M''
    and ce.isactive = ''Y''
   where oc.pp_order_id = PP_Order.PP_Order_ID
     and oc.pp_order_cost_trxtype in (''MR'', ''CO'')
     and oc.cumulatedamt - oc.postcalculationamt <> 0) THEN ''Y'' ELSE ''N'' END)',
    Updated=TO_TIMESTAMP('2026-12-18 10:40:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Column_ID=593510
;
