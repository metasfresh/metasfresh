-- Connect-Transport (CT): indexes of the portal lookup (CTPortalRepository).
-- The portal looks a sales order up by the customer's reference (C_Order.POReference) and then reads the order's delivery plannings
-- (M_Delivery_Planning.C_Order_ID); no migration in the repository creates an index on either column (IF NOT EXISTS: harmless where one exists).
-- AD_MigrationScript 5842650 allocated from the central ID server.

CREATE INDEX IF NOT EXISTS C_Order_POReference_SOTrx ON C_Order (POReference) WHERE IsSOTrx = 'Y' AND POReference IS NOT NULL
;

CREATE INDEX IF NOT EXISTS M_Delivery_Planning_C_Order_ID ON M_Delivery_Planning (C_Order_ID) WHERE C_Order_ID IS NOT NULL
;
