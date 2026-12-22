-- Connect-Transport (CT): indexes for the lookup of the keyed delivery plannings of a shipment. It runs in the completion of every sales shipment
-- (M_InOut_CTStopAttachments: is there a stop to link?) and in the work package that links the entries (CTDeliveryPlanningRepository#getKeyedByInOutId,
-- #getKeyedByScheduleIds, #existsKeyedByInOutIdOrScheduleIds): plannings that name the shipment, or have its shipment schedule, and carry a stop key.
-- Partial indexes: only plannings that were sent to Connect-Transport are in them, so they stay empty where it is not used.
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841890 (file prefix)
-- No new AD_* rows.

CREATE INDEX IF NOT EXISTS M_Delivery_Planning_CT_InOut ON M_Delivery_Planning (M_InOut_ID) WHERE CT_StopKey IS NOT NULL;
CREATE INDEX IF NOT EXISTS M_Delivery_Planning_CT_ShipmentSchedule ON M_Delivery_Planning (M_ShipmentSchedule_ID) WHERE CT_StopKey IS NOT NULL;
