-- Connect-Transport (CT): the automatic print of a stop's tour labels runs as an async work package, enqueued by the start of a picking job or the import
-- of a tour assignment: the trigger does not wait for the report renders and is not failed by a print failure (that is notified to the dispatcher).
-- Own queue processor, one thread (the print takes the lock of the stop's run).
-- IDs allocated from the central ID server, one call per ID:
--   AD_MigrationScript 5842710 (file prefix)
--   C_Queue_PackageProcessor 540118
--   C_Queue_Processor 540088
--   C_Queue_Processor_Assign 540132

INSERT INTO C_Queue_PackageProcessor (AD_Client_ID, AD_Org_ID, Classname, C_Queue_PackageProcessor_ID, Created, CreatedBy, EntityType, InternalName, IsActive, Updated, UpdatedBy)
VALUES (0, 0, 'de.metas.connecttransport.label.async.CTTourLabelPrintWorkpackageProcessor', 540118 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 20:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport',
        'CTTourLabelPrintWorkpackageProcessor', 'Y', TO_TIMESTAMP('2026-12-28 20:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO C_Queue_Processor (AD_Client_ID, AD_Org_ID, C_Queue_Processor_ID, Created, CreatedBy, IsActive, KeepAliveTimeMillis, Name, PoolSize, Updated, UpdatedBy)
VALUES (0, 0, 540088 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 20:00:01', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 1000, 'CTTourLabelPrintWorkpackageProcessor', 1, TO_TIMESTAMP('2026-12-28 20:00:01', 'YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO C_Queue_Processor_Assign (AD_Client_ID, AD_Org_ID, C_Queue_PackageProcessor_ID, C_Queue_Processor_Assign_ID, C_Queue_Processor_ID, Created, CreatedBy, IsActive, Updated, UpdatedBy)
VALUES (0, 0, 540118, 540132 /*From ID Server*/, 540088, TO_TIMESTAMP('2026-12-28 20:00:02', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', TO_TIMESTAMP('2026-12-28 20:00:02', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
