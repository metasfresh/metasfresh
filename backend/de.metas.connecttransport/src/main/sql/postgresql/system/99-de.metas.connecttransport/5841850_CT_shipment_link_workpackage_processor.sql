-- Connect-Transport (CT): the link of a stop's proof of delivery and delivery note to a shipment that is completed after the stop was reported runs as an
-- async work package, enqueued in the transaction that completes the shipment: it is not lost with a crash after the commit, a failure stays in
-- C_Queue_WorkPackage (error text, retry) and does not fail the completion. Own queue processor, one thread (the work takes the lock of the stop's run).
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841850 (file prefix)
--   C_Queue_PackageProcessor 540117
--   C_Queue_Processor 540087
--   C_Queue_Processor_Assign 540131

INSERT INTO C_Queue_PackageProcessor (AD_Client_ID, AD_Org_ID, Classname, C_Queue_PackageProcessor_ID, Created, CreatedBy, EntityType, InternalName, IsActive, Updated, UpdatedBy)
VALUES (0, 0, 'de.metas.connecttransport.result.async.CTShipmentLinkWorkpackageProcessor', 540117 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 10:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport',
        'CTShipmentLinkWorkpackageProcessor', 'Y', TO_TIMESTAMP('2026-12-22 10:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO C_Queue_Processor (AD_Client_ID, AD_Org_ID, C_Queue_Processor_ID, Created, CreatedBy, IsActive, KeepAliveTimeMillis, Name, PoolSize, Updated, UpdatedBy)
VALUES (0, 0, 540087 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 10:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 1000, 'CTShipmentLinkWorkpackageProcessor', 1, TO_TIMESTAMP('2026-12-22 10:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO C_Queue_Processor_Assign (AD_Client_ID, AD_Org_ID, C_Queue_PackageProcessor_ID, C_Queue_Processor_Assign_ID, C_Queue_Processor_ID, Created, CreatedBy, IsActive, Updated, UpdatedBy)
VALUES (0, 0, 540117, 540131 /*From ID Server*/, 540087, TO_TIMESTAMP('2026-12-22 10:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', TO_TIMESTAMP('2026-12-22 10:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
