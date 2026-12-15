-- Run mode: SWING_CLIENT

-- 2026-12-10T08:09:21.979Z
INSERT INTO AD_Element (AD_Client_ID,AD_Element_ID,AD_Org_ID,ColumnName,Created,CreatedBy,Description,EntityType,Help,IsActive,Name,PrintName,Updated,UpdatedBy) VALUES (0,585724,0,'IsOrderCancelled',TO_TIMESTAMP('2026-12-10 08:09:20.739000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Zeigt an, ob der Auftrag storniert wurde.','D','Ist dieses Feld gesetzt, hat der Auftrag den Belegstatus „Storniert“ und wird nicht weiter bearbeitet (keine Lieferung, keine Abrechnung). Das Feld wird automatisch aus dem Belegstatus ermittelt und kann nicht manuell geändert werden. Im Fenster „Auftrag“ ist standardmäßig ein Filter auf „Storniert = Nein“ gesetzt; entfernen Sie den Filter, um auch stornierte Aufträge anzuzeigen.','Y','Storniert','Storniert',TO_TIMESTAMP('2026-12-10 08:09:20.739000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-10T08:09:22.040Z
INSERT INTO AD_Element_Trl (AD_Language,AD_Element_ID, CommitWarning,Description,Help,Name,PO_Description,PO_Help,PO_Name,PO_PrintName,PrintName,WEBUI_NameBrowse,WEBUI_NameNew,WEBUI_NameNewBreadcrumb, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Element_ID, t.CommitWarning,t.Description,t.Help,t.Name,t.PO_Description,t.PO_Help,t.PO_Name,t.PO_PrintName,t.PrintName,t.WEBUI_NameBrowse,t.WEBUI_NameNew,t.WEBUI_NameNewBreadcrumb, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Element t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Element_ID=585724 AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID)
;

-- Element: IsOrderCancelled
-- 2026-12-10T08:11:58.897Z
UPDATE AD_Element_Trl SET Description='Indicates whether the order has been cancelled.', Help='If this field is set, the order has the document status "Voided" and will not be processed further (no delivery, no invoicing). The value is derived automatically from the document status and cannot be changed manually. The "Sales Order" window filters on "Cancelled = No" by default; remove the filter to also see cancelled orders.', IsTranslated='Y', Name='Cancelled', PrintName='Cancelled',Updated=TO_TIMESTAMP('2026-12-10 08:11:58.897000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=585724 AND AD_Language='en_US'
;

-- 2026-12-10T08:11:58.951Z
UPDATE AD_Element base SET Description=trl.Description, Help=trl.Help, Name=trl.Name, PrintName=trl.PrintName, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='en_US' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-10T08:12:13.582Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(585724,'en_US')
;

-- Column: C_Order.IsOrderCancelled
-- 2026-12-10T08:14:27.670Z
INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Table_ID,CloningStrategy,ColumnName,ColumnSQL,Created,CreatedBy,DDL_NoForeignKey,DefaultValue,Description,EntityType,FacetFilterSeqNo,FieldLength,FilterDefaultValue,FilterOperator,Help,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterInactiveValues,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,Name,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,Version) VALUES (0,593985,585724,0,20,259,'XX','IsOrderCancelled','(CASE WHEN C_Order.DocStatus IN (''VO'', ''RE'') THEN ''Y'' ELSE ''N'' END)',TO_TIMESTAMP('2026-12-10 08:14:26.348000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'N','N','Zeigt an, ob der Auftrag storniert wurde.','D',0,1,'N','E','Ist dieses Feld gesetzt, hat der Auftrag den Belegstatus „Storniert“ und wird nicht weiter bearbeitet (keine Lieferung, keine Abrechnung). Das Feld wird automatisch aus dem Belegstatus ermittelt und kann nicht manuell geändert werden. Im Fenster „Auftrag“ ist standardmäßig ein Filter auf „Storniert = Nein“ gesetzt; entfernen Sie den Filter, um auch stornierte Aufträge anzuzeigen.','Y','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','Y','N','N','N','Y','N','N','N','N','N','N','N','N',0,'Storniert',0,0,TO_TIMESTAMP('2026-12-10 08:14:26.348000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,0)
;

-- 2026-12-10T08:14:27.747Z
INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID, Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Column_ID=593985 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;

-- 2026-12-10T08:14:27.867Z
/* DDL */  select update_Column_Translation_From_AD_Element(585724)
;

-- Column: C_Order.IsOrderCancelled
-- 2026-12-10T08:58:07.692Z
UPDATE AD_Column SET FilterDefaultValue='', IsSelectionColumn='N',Updated=TO_TIMESTAMP('2026-12-10 08:58:07.692000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Column_ID=593985
;

-- 2026-12-10T09:06:26.293Z
INSERT INTO AD_Element (AD_Client_ID,AD_Element_ID,AD_Org_ID,ColumnName,Created,CreatedBy,Description,EntityType,Help,IsActive,Name,PrintName,Updated,UpdatedBy) VALUES (0,585725,0,'IsOrderFullyInvoiced',TO_TIMESTAMP('2026-12-10 09:06:25.432000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Zeigt an, ob der Auftrag vollständig abgerechnet wurde.','D','Ist dieses Feld gesetzt, wurden alle Positionen des Auftrags vollständig in Rechnung gestellt (Abrechnungsstatus „Vollständig abgerechnet“). Teilweise oder nicht abgerechnete Aufträge sind nicht markiert. Das Feld wird automatisch aus dem Abrechnungsstatus ermittelt und kann nicht manuell geändert werden. Im Fenster „Auftrag“ ist standardmäßig ein Filter auf „Vollständig abgerechnet = Nein“ gesetzt; entfernen Sie den Filter, um auch abgerechnete Aufträge anzuzeigen.','Y','Vollständig abgerechnet','Vollständig abgerechnet',TO_TIMESTAMP('2026-12-10 09:06:25.432000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-10T09:06:26.359Z
INSERT INTO AD_Element_Trl (AD_Language,AD_Element_ID, CommitWarning,Description,Help,Name,PO_Description,PO_Help,PO_Name,PO_PrintName,PrintName,WEBUI_NameBrowse,WEBUI_NameNew,WEBUI_NameNewBreadcrumb, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Element_ID, t.CommitWarning,t.Description,t.Help,t.Name,t.PO_Description,t.PO_Help,t.PO_Name,t.PO_PrintName,t.PrintName,t.WEBUI_NameBrowse,t.WEBUI_NameNew,t.WEBUI_NameNewBreadcrumb, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Element t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Element_ID=585725 AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID)
;

-- Element: IsOrderFullyInvoiced
-- 2026-12-10T09:07:56.898Z
UPDATE AD_Element_Trl SET Description='Indicates whether the order has been fully invoiced.', Help='If this field is set, all lines of the order have been fully invoiced (invoice status "Fully invoiced"). Partially invoiced or uninvoiced orders are not flagged. The value is derived automatically from the invoice status and cannot be changed manually. The "Sales Order" window filters on "Fully Invoiced = No" by default; remove the filter to also see invoiced orders.', IsTranslated='Y', Name='Fully Invoiced', PrintName='Fully Invoiced',Updated=TO_TIMESTAMP('2026-12-10 09:07:56.898000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=585725 AND AD_Language='en_US'
;

-- 2026-12-10T09:07:56.956Z
UPDATE AD_Element base SET Description=trl.Description, Help=trl.Help, Name=trl.Name, PrintName=trl.PrintName, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='en_US' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-10T09:08:13.996Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(585725,'en_US')
;

-- Column: C_Order.IsOrderFullyInvoiced
-- 2026-12-10T09:12:40.670Z
INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Table_ID,CloningStrategy,ColumnName,ColumnSQL,Created,CreatedBy,DDL_NoForeignKey,DefaultValue,Description,EntityType,FacetFilterSeqNo,FieldLength,Help,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterInactiveValues,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,Name,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,Version) VALUES (0,593986,585725,0,20,259,'XX','IsOrderFullyInvoiced','(CASE WHEN C_Order.QtyOrdered > 0 AND C_Order.QtyOrdered <= C_Order.QtyInvoiced THEN ''Y'' ELSE ''N'' END)',TO_TIMESTAMP('2026-12-10 09:12:39.331000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'N','N','Zeigt an, ob der Auftrag vollständig abgerechnet wurde.','D',0,1,'Ist dieses Feld gesetzt, wurden alle Positionen des Auftrags vollständig in Rechnung gestellt (Abrechnungsstatus „Vollständig abgerechnet“). Teilweise oder nicht abgerechnete Aufträge sind nicht markiert. Das Feld wird automatisch aus dem Abrechnungsstatus ermittelt und kann nicht manuell geändert werden. Im Fenster „Auftrag“ ist standardmäßig ein Filter auf „Vollständig abgerechnet = Nein“ gesetzt; entfernen Sie den Filter, um auch abgerechnete Aufträge anzuzeigen.','Y','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','N','N','N','N','N',0,'Vollständig abgerechnet',0,0,TO_TIMESTAMP('2026-12-10 09:12:39.331000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,0)
;

-- 2026-12-10T09:12:40.729Z
INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID, Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Column_ID=593986 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;

-- 2026-12-10T09:12:46.252Z
/* DDL */  select update_Column_Translation_From_AD_Element(585725)
;
