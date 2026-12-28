-- Connect-Transport (CT): index for the picking gate. For every Connect-Transport row of the picking lists (mobile job list, desktop picking) and
-- at every job start, the gate looks up the current delivery planning of the shipment schedule: the newest active one
-- (MAX(M_Delivery_Planning_ID) WHERE M_ShipmentSchedule_ID = ? AND IsActive = 'Y'). The existing index on M_ShipmentSchedule_ID is partial
-- (CT_StopKey IS NOT NULL) and does not serve that lookup.
CREATE INDEX IF NOT EXISTS M_Delivery_Planning_ShipmentSchedule_Active ON M_Delivery_Planning (M_ShipmentSchedule_ID, M_Delivery_Planning_ID) WHERE IsActive = 'Y';
