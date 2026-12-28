-- Connect-Transport (CT): the portal lookup by the customer's supplier order reference reads C_Order.ExternalId (CTPortalRepository).
-- The unique index C_Order_ExternalHeader_ID starts with ExternalSystem_ID, so it does not serve a lookup by ExternalId alone.
-- AD_MigrationScript 5842690 allocated from the central ID server.

CREATE INDEX IF NOT EXISTS C_Order_ExternalId_SOTrx ON C_Order (ExternalId) WHERE IsSOTrx = 'Y' AND ExternalId IS NOT NULL
;
