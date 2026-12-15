/*
 * #%L
 * de.metas.vatid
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


package de.metas.vatid;

import de.metas.tax.api.VATIdentifier;
import org.adempiere.exceptions.AdempiereException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link VATaxIDValidationUtil#validate(VATIdentifier)}, the static call made by the save-time interceptor.
 */
class VATaxIDValidationUtilTest
{
	@Test
	void validate_plainSwissUid_doesNotThrow()
	{
		assertThatCode(() -> VATaxIDValidationUtil.validate(VATIdentifier.of("CHE-267.971.694")))
				.doesNotThrowAnyException();
	}

	@Test
	void validate_plainSwissUidWithWrongCheckDigit_throws()
	{
		assertThatThrownBy(() -> VATaxIDValidationUtil.validate(VATIdentifier.of("CHE267971695")))
				.isInstanceOf(AdempiereException.class);
	}

	@Test
	void validate_null_doesNotThrow()
	{
		assertThatCode(() -> VATaxIDValidationUtil.validate(null))
				.doesNotThrowAnyException();
	}
}
