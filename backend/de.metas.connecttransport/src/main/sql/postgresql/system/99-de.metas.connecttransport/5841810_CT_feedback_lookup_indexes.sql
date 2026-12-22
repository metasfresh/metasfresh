-- Connect-Transport (CT): indexes for the lookups of the feedback event handling (one lookup per event).
-- 1. The stop is found by its key without regard to case (CTDeliveryPlanningRepository#getByStopKey: UPPER(CT_StopKey) = UPPER(?) and CT_RunDate):
--    the existing index (CT_StopKey, CT_RunDate) cannot serve that, so a functional index on UPPER(CT_StopKey) is added. Chosen over storing the key
--    in one case, because the key is written by the send (and by existing rows) in the case of the place id; no data change is needed.
-- 2. A repeated cancel is recognised by the last applied event (CTDeliveryPlanningRepository#getByLastEvent: CT_LastEventAt, CT_ResultCode):
--    partial index, only plannings that ever had an event are in it.
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841810 (file prefix)
-- No new AD_* rows.

CREATE INDEX M_Delivery_Planning_CT_StopKey_Upper_RunDate ON M_Delivery_Planning (UPPER(CT_StopKey), CT_RunDate);
CREATE INDEX M_Delivery_Planning_CT_LastEventAt ON M_Delivery_Planning (CT_LastEventAt, CT_ResultCode) WHERE CT_LastEventAt IS NOT NULL;
