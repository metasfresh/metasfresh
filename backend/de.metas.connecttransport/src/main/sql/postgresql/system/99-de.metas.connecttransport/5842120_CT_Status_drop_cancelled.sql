-- IDs allocated from idserver.metas.de (central ID server): AD_MigrationScript 5842120 (file prefix)
-- Connect-Transport: drop the unused value C (cancelled) of the "CT Delivery Planning Status" list. Nothing writes it.

SELECT backup_table('m_delivery_planning', '_ct_status_c');

UPDATE M_Delivery_Planning SET CT_Status=NULL WHERE CT_Status='C';

DELETE FROM AD_Ref_List_Trl WHERE AD_Ref_List_ID=544411;
DELETE FROM AD_Ref_List WHERE AD_Ref_List_ID=544411;

ALTER TABLE M_Delivery_Planning DROP CONSTRAINT IF EXISTS M_Delivery_Planning_CT_Status_Check;
ALTER TABLE M_Delivery_Planning ADD CONSTRAINT M_Delivery_Planning_CT_Status_Check CHECK (CT_Status IN ('O','P','D','F'));
