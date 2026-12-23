package de.metas.impexp;

/*
 * #%L
 * de.metas.adempiere.adempiere.base
 * %%
 * Copyright (C) 2020 metas GmbH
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

public interface ImportRecordsAsyncExecutor
{
	/**
	 * Boolean work package parameter that an implementation sets on every work package it schedules.
	 * A work package and a synchronous import can carry the same request; this marker lets the import process tell them apart.
	 */
	String PARAM_IsAsyncImportWorkpackage = "IsAsyncImportWorkpackage";

	AsyncImportRecordsResponse schedule(ImportRecordsRequest request);
}
