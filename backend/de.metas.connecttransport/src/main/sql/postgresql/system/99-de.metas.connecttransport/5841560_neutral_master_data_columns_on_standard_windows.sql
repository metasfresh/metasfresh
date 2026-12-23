-- The vendor-neutral master-data columns of the carrier transmission (Connect-Transport is its first user) on their standard windows, as
-- Advanced Edit fields (human decision 2026-12-21: on the vanilla windows, but advanced edit only; not in the grid):
--   Lieferweg (142): Beginn Auftragsübermittlung (OrderTransmissionStartTime), Auftragsannahmeschluss (OrderCutOffTime)
--   Lager und Lagerort (139): Platz-ID beim Transportdienstleister (CarrierPlaceId)
--   Touren (540331): Tourart (M_Tour.TourType)
--   Auftrag (143): Tourart (C_Order.TourType, overrides the tour type of the customer tours for this order)
--   Geschäftspartner (123), tab Adresse: Lieferinformationen (C_BPartner_Location.DeliveryInfo)
-- No customer override window exists for any of these windows (checked on a customer database: the only override window there overrides window 140).
-- Labels come from the columns' elements (de_DE, de_CH, en_US translated there); the description falls back to the column's.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841560 (file prefix)
--   AD_Field 789542 .. 789547
--   AD_UI_Element 656993 .. 656998

-- shipper window 142, tab 185: group "times"
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,SeqNo,SeqNoGrid,Updated,UpdatedBy) VALUES (0,593999,789542 /*From ID Server*/,0,185,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,0,'D','Y','Y','N','N','N','N','N','N','Beginn Auftragsübermittlung',130,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789542,0,185,553769,656993 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Y','Y','Y','N','N','Beginn Auftragsübermittlung',30,0,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,SeqNo,SeqNoGrid,Updated,UpdatedBy) VALUES (0,593998,789543 /*From ID Server*/,0,185,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,0,'D','Y','Y','N','N','N','N','N','N','Auftragsannahmeschluss',140,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789543,0,185,553769,656994 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Y','Y','Y','N','N','Auftragsannahmeschluss',40,0,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

-- warehouse window 139, tab 177: group "definition"
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,SeqNo,SeqNoGrid,Updated,UpdatedBy) VALUES (0,594002,789544 /*From ID Server*/,0,177,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,0,'D','Y','Y','N','N','N','N','N','N','Platz-ID beim Transportdienstleister',240,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789544,0,177,540173,656995 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Y','Y','Y','N','N','Platz-ID beim Transportdienstleister',70,0,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

-- tour window 540331, tab 540796: primary group
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,SeqNo,SeqNoGrid,Updated,UpdatedBy) VALUES (0,594000,789545 /*From ID Server*/,0,540796,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,0,'D','Y','Y','N','N','N','N','N','N','Tourart',50,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789545,0,540796,540254,656996 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Y','Y','Y','N','N','Tourart',20,0,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

-- sales order window 143, tab 186: group "advanced edit", after the shipper fields
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,SeqNo,SeqNoGrid,Updated,UpdatedBy) VALUES (0,594001,789546 /*From ID Server*/,0,186,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,0,'D','Y','Y','N','N','N','N','N','N','Tourart',1070,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789546,0,186,540499,656997 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Y','Y','Y','N','N','Tourart',525,0,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

-- business partner window 123, address tab 222: next to the shipper fields of the address (before Org / Client)
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,SeqNo,SeqNoGrid,Updated,UpdatedBy) VALUES (0,594003,789547 /*From ID Server*/,0,222,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,0,'D','Y','Y','N','N','N','N','N','N','Lieferinformationen',230,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789547,0,222,1000034,656998 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Y','Y','Y','N','N','Lieferinformationen',129,0,0,TO_TIMESTAMP('2026-12-21 23:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

-- field translations of all system languages, from the columns' element translations
INSERT INTO AD_Field_Trl (AD_Language,AD_Field_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Field_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Field t WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Field_ID IN (789542, 789543, 789544, 789545, 789546, 789547) AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID)
;

UPDATE AD_Field_Trl SET Name = et.Name, IsTranslated = et.IsTranslated, Updated = TO_TIMESTAMP('2026-12-21 23:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
FROM AD_Field f
JOIN AD_Column c ON c.AD_Column_ID = f.AD_Column_ID
JOIN AD_Element_Trl et ON et.AD_Element_ID = c.AD_Element_ID
WHERE AD_Field_Trl.AD_Field_ID = f.AD_Field_ID
  AND et.AD_Language = AD_Field_Trl.AD_Language
  AND f.AD_Field_ID IN (789542, 789543, 789544, 789545, 789546, 789547)
;

-- field descriptions where the column's own would mislead on this window
UPDATE AD_Field SET Description = 'Überschreibt für diesen Auftrag die Tourart der Touren der Lieferadresse (Tagtour oder Nachttour).', Updated = TO_TIMESTAMP('2026-12-21 23:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Field_ID = 789546
;
UPDATE AD_Field SET Description = 'Ständiger Liefervermerk dieser Adresse, z.B. für den Fahrer.', Updated = TO_TIMESTAMP('2026-12-21 23:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Field_ID = 789547
;
UPDATE AD_Field_Trl SET Description = f.Description, Updated = TO_TIMESTAMP('2026-12-21 23:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
FROM AD_Field f WHERE AD_Field_Trl.AD_Field_ID = f.AD_Field_ID AND f.AD_Field_ID IN (789546, 789547) AND AD_Field_Trl.AD_Language IN ('de_DE', 'de_CH')
;
UPDATE AD_Field_Trl SET Description = 'Overrides, for this order, the tour type of the tours of the delivery address (day or night tour).', Updated = TO_TIMESTAMP('2026-12-21 23:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Field_ID = 789546 AND AD_Language = 'en_US'
;
UPDATE AD_Field_Trl SET Description = 'Standing delivery note of this address, e.g. for the driver.', Updated = TO_TIMESTAMP('2026-12-21 23:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Field_ID = 789547 AND AD_Language = 'en_US'
;
