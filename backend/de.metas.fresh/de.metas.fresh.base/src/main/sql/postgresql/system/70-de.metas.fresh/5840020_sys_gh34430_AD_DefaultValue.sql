/*
 * #%L
 * de.metas.fresh.base
 * %%
 * Copyright (C) 2026 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

-- 2026-12-14T10:13:00.000Z
-- Create table AD_DefaultValue if it does not exist
CREATE TABLE IF NOT EXISTS AD_DefaultValue
(
    AD_DefaultValue_ID  numeric(10)              NOT NULL,
    AD_Client_ID        numeric(10)              NOT NULL,
    AD_Org_ID           numeric(10)              NOT NULL,
    IsActive            char(1)      DEFAULT 'Y' NOT NULL CHECK (IsActive IN ('Y', 'N')),
    Created             timestamp with time zone DEFAULT now() NOT NULL,
    CreatedBy           numeric(10)              NOT NULL,
    Updated             timestamp with time zone DEFAULT now() NOT NULL,
    UpdatedBy           numeric(10)              NOT NULL,
    AD_Table_ID         numeric(10),
    AD_Column_ID        numeric(10),
    AD_Window_ID        numeric(10),
    AD_Field_ID         numeric(10),
    AD_Process_ID       numeric(10),
    AD_Process_Para_ID  numeric(10),
    Name                varchar(255),
    Description         varchar(255),
    DefaultValue        varchar(2000),
    CONSTRAINT AD_DefaultValue_Key PRIMARY KEY (AD_DefaultValue_ID)
)
;

-- 2026-12-14T10:13:00.000Z
CREATE INDEX IF NOT EXISTS AD_DefaultValue_AD_Process_Para_ID
    ON AD_DefaultValue (AD_Process_Para_ID)
;
