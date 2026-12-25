/*
 * #%L
 * de.metas.business.rest-api-impl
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


package de.metas.rest_api.v2.externlasystem;

import de.metas.common.externalsystem.error.JsonHttpUploadFailure;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Every kind of upload failure the integration service can report has a counterpart in metasfresh. */
public class ExternalSystemServiceUploadFailureKindTest
{
	@ParameterizedTest
	@EnumSource(JsonHttpUploadFailure.Kind.class)
	public void everyKindIsMapped(final JsonHttpUploadFailure.Kind kind)
	{
		assertThat(ExternalSystemService.toHttpUploadFailureKindOrNull(kind)).isNotNull();
		assertThat(ExternalSystemService.toHttpUploadFailureKindOrNull(kind).name()).isEqualTo(kind.name());
	}
}
