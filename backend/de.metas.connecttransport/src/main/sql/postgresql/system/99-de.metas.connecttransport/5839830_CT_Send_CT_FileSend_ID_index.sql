-- Connect-Transport (CT): index on CT_Send.CT_FileSend_ID.
-- The sends of an upload file are read by this column (outbound JSON of the file, upload success / error callbacks), and the
-- self FK CTFileSend_CTSend is checked by it on every CT_Send delete.
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5839830 (file prefix)

CREATE INDEX IF NOT EXISTS CT_Send_CT_FileSend_ID ON CT_Send (CT_FileSend_ID);
