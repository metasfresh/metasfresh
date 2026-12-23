-- Connect-Transport (CT): index on CT_Send_Planning.M_Delivery_Planning_ID.
-- A deleted delivery planning takes its send-snapshot rows with it (interceptor M_Delivery_Planning_CTSendSnapshot: delete by
-- M_Delivery_Planning_ID), and the FK MDeliveryPlanning_CTSendPlanning is checked on every planning delete; both look up by this column.
-- (Lookups by CT_Send_ID use the unique index CT_Send_Planning_Send_Planning_UQ.)
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5839580 (file prefix)

CREATE INDEX IF NOT EXISTS CT_Send_Planning_M_Delivery_Planning_ID ON CT_Send_Planning (M_Delivery_Planning_ID);
