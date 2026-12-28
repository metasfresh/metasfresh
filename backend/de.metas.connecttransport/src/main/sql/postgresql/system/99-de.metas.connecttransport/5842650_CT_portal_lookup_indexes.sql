-- Connect-Transport (CT): indexes of the portal lookup (CTPortalRepository).
-- The portal looks a sales order up by its document no. or by the customer's order reference (C_Order.POReference), then reads the order's delivery
-- plannings (M_Delivery_Planning.C_Order_ID). No migration in the repository creates an index led by one of these columns: C_Order_DocumentNo_UQ starts
-- with AD_Org_ID.
-- The predicates do not name IsSOTrx: the query binds IsSOTrx as a parameter, which a generic plan cannot match against a partial-index predicate.
--
-- Plain CREATE INDEX (the migration runner applies scripts inside one transaction, so CREATE INDEX CONCURRENTLY is not usable). While it builds,
-- it blocks writes to the table (SHARE lock). IF NOT EXISTS keeps it a no-op on an instance where the index was created beforehand
-- (on a large C_Order: CREATE INDEX CONCURRENTLY with the same name before the rollout).
-- AD_MigrationScript 5842650 allocated from the central ID server.

CREATE INDEX IF NOT EXISTS C_Order_DocumentNo ON C_Order (DocumentNo)
;

CREATE INDEX IF NOT EXISTS C_Order_POReference ON C_Order (POReference) WHERE POReference IS NOT NULL
;

CREATE INDEX IF NOT EXISTS M_Delivery_Planning_C_Order_ID ON M_Delivery_Planning (C_Order_ID) WHERE C_Order_ID IS NOT NULL
;
