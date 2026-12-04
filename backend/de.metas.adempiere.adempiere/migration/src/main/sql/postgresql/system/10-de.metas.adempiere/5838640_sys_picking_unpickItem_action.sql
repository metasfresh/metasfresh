-- Run mode: SWING_CLIENT

-- Picking mobile app: per-role action "unpickItem" (button "Unpack item" on the picking job screen).
-- Mobile_Application_ID 540002 = Picking.
INSERT INTO Mobile_Application_Action (AD_Client_ID,AD_Org_ID,Created,CreatedBy,Description,InternalName,IsActive,Mobile_Application_Action_ID,Mobile_Application_ID,Updated,UpdatedBy)
VALUES (0,0,TO_TIMESTAMP('2026-12-04 19:09:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Unpack a product + quantity from the picking job screen','unpickItem','Y',540009/*From ID Server*/,540002,TO_TIMESTAMP('2026-12-04 19:09:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- Roles whose picking access does not allow all actions keep the button: one grant per such role.
-- Self-adapting: reads this instance's rows when it runs; no such row -> nothing inserted.
INSERT INTO Mobile_Application_Action_Access (AD_Client_ID,AD_Org_ID,AD_Role_ID,Created,CreatedBy,IsActive,Mobile_Application_Action_Access_ID,Mobile_Application_Action_ID,Mobile_Application_ID,Updated,UpdatedBy)
SELECT r.AD_Client_ID, r.AD_Org_ID, r.AD_Role_ID,
       TO_TIMESTAMP('2026-12-04 19:09:01.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC', 100, 'Y',
       nextval('mobile_application_action_access_seq'), 540009, 540002,
       TO_TIMESTAMP('2026-12-04 19:09:01.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC', 100
FROM (SELECT DISTINCT ON (a.AD_Role_ID) a.AD_Client_ID, a.AD_Org_ID, a.AD_Role_ID
      FROM Mobile_Application_Access a
      WHERE a.Mobile_Application_ID = 540002 AND a.IsAllowAllActions = 'N'
        AND NOT EXISTS (SELECT 1 FROM Mobile_Application_Action_Access g
                        WHERE g.AD_Role_ID = a.AD_Role_ID AND g.Mobile_Application_Action_ID = 540009)
      ORDER BY a.AD_Role_ID, a.IsActive DESC, a.Mobile_Application_Access_ID) r
;
