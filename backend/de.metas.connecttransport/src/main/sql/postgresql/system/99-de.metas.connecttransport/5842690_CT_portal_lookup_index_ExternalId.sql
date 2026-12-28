-- Connect-Transport (CT): the portal lookup by the customer's supplier order reference reads C_Order.ExternalId (CTPortalRepository).
-- The unique index C_Order_ExternalHeader_ID starts with ExternalSystem_ID, so it does not serve a lookup by ExternalId alone.
-- The predicate does not name IsSOTrx: the query binds IsSOTrx as a parameter, which a generic plan cannot match against a partial-index predicate.
--
-- Plain CREATE INDEX (the migration runner applies scripts inside one transaction, so CREATE INDEX CONCURRENTLY is not usable). While it builds,
-- it blocks writes to C_Order (SHARE lock). IF NOT EXISTS keeps it a no-op on an instance where the index was created beforehand
-- (on a large C_Order: CREATE INDEX CONCURRENTLY with the same name before the rollout).
-- AD_MigrationScript 5842690 allocated from the central ID server.

CREATE INDEX IF NOT EXISTS C_Order_ExternalId ON C_Order (ExternalId) WHERE ExternalId IS NOT NULL
;
