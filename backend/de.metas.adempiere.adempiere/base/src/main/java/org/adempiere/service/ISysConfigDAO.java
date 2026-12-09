package org.adempiere.service;

/*
 * #%L
 * de.metas.adempiere.adempiere.base
 * %%
 * Copyright (C) 2015 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

import de.metas.organization.ClientAndOrgId;
import de.metas.util.ISingletonService;
import de.metas.util.OptionalBoolean;
import lombok.NonNull;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

public interface ISysConfigDAO extends ISingletonService
{
	/**
	 * Notes:
	 * <ul>
	 * <li>If we run as spring application, then values can also be set via commandLine <code>-Dname=value</code> or via spring <code>application.properties</code> to take precendence over the
	 * <code>AD_SysConfig</code> record.<br>
	 * But note that in this case, <code>AD_Client_ID</code> and <code>AD_Org_ID</code> are ignored.
	 * <li>If there is more than one matching record, the value of the first <code>AD_SysConfig</code> record, according to <code>ORDER BY AD_Client_ID DESC, AD_Org_ID DESC</code> will be returned.
	 * </ul>
	 */
	Optional<String> getValue(String name, ClientAndOrgId clientAndOrgId);

	List<String> retrieveNamesForPrefix(String prefix, ClientAndOrgId clientAndOrgId);

	void setValue(@NonNull final String name, @Nullable final String value, @NonNull final ClientAndOrgId clientAndOrgId);

	void setValue(@NonNull final String name, final boolean value, @NonNull final ClientAndOrgId clientAndOrgId);

	void setValue(@NonNull final String name, final int value, @NonNull final ClientAndOrgId clientAndOrgId);

	/**
	 * @return the raw {@code Value} of exactly the given row, without falling back to other client/org rows and without
	 * normalizing the no-value marker {@code "-"}; empty if there is no such row
	 */
	Optional<String> getValueOfExactRow(@NonNull String name, @NonNull ClientAndOrgId clientAndOrgId);

	/** Deletes exactly the given row, if it exists; reads then fall back to the next less specific row. */
	void deleteExactRow(@NonNull String name, @NonNull ClientAndOrgId clientAndOrgId);

	/**
	 * Intended for test tooling that restores exactly the row it changed (value and {@code IsActive}).
	 *
	 * @return {@code IsActive} of exactly the given row; {@link OptionalBoolean#UNKNOWN} if there is no such row. Reads ignore an inactive
	 * row, so a value written to it with {@link #setValue(String, String, ClientAndOrgId)} does not take effect until the row is activated.
	 */
	OptionalBoolean isActiveExactRow(@NonNull String name, @NonNull ClientAndOrgId clientAndOrgId);

	/**
	 * Sets {@code IsActive} of exactly the given row, if it exists.
	 * <p>
	 * Intended for test tooling that restores exactly the row it changed (value and {@code IsActive}).
	 */
	void setActiveExactRow(@NonNull String name, @NonNull ClientAndOrgId clientAndOrgId, boolean active);

	/**
	 * Reads the raw value of the {@code AD_SysConfig} record with exactly the given name, client and org, whether it is active or not.
	 * The DB only makes the active record unique ({@code ad_sysconfig_unique}); if inactive duplicates exist besides it, this method throws.
	 * Unlike {@link #getValue(String, ClientAndOrgId)} it ignores the client/org fallback, the cache and the spring properties.
	 *
	 * @return the record's {@code Value} (as stored, i.e. including a no-value marker), or empty if there is no such record
	 */
	Optional<String> getRecordValue(@NonNull String name, @NonNull ClientAndOrgId clientAndOrgId);

	/**
	 * Throws if more than one {@code AD_SysConfig} record has exactly the given name, client and org (the DB allows inactive duplicates).
	 *
	 * @return {@code true} if the {@code AD_SysConfig} record with exactly the given name, client and org exists and is active; {@code false} if it is inactive or does not exist
	 */
	boolean isRecordActive(@NonNull String name, @NonNull ClientAndOrgId clientAndOrgId);

	/**
	 * Deletes the {@code AD_SysConfig} record with exactly the given name, client and org (active or not); does nothing if there is none.
	 * Throws if more than one such record exists (the DB allows inactive duplicates).
	 */
	void deleteRecord(@NonNull String name, @NonNull ClientAndOrgId clientAndOrgId);

	/** @return the ConfigurationLevel ('S'/'C'/'O') declared on the System-level (client=0,org=0) record, or empty if none. */
	Optional<String> getConfigurationLevel(@NonNull String name);
}
