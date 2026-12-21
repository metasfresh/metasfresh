-- Connect-Transport (CT): the check constraint of CT_Send.CT_SendStatus allows the new list values U (result unknown) and R (rejected)
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841690 (file prefix)
SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send DROP CONSTRAINT IF EXISTS CT_Send_CT_SendStatus_Check');
SELECT public.db_alter_table('CT_Send', 'ALTER TABLE public.CT_Send ADD CONSTRAINT CT_Send_CT_SendStatus_Check CHECK (CT_SendStatus IN (''P'', ''S'', ''E'', ''U'', ''R''))');
