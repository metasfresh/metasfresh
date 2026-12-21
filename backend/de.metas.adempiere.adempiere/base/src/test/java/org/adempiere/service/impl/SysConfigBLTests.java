package org.adempiere.service.impl;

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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

import com.google.common.collect.ImmutableSet;
import de.metas.document.DocTypeId;
import de.metas.organization.ClientAndOrgId;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_AD_SysConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(AdempiereTestWatcher.class)
public class SysConfigBLTests
{
	private IQueryBL queryBL;
	private ISysConfigBL sysConfigBL;

	@BeforeEach
	public void beforeEach()
	{
		AdempiereTestHelper.get().init();
		queryBL = Services.get(IQueryBL.class);
		sysConfigBL = Services.get(ISysConfigBL.class);
	}

	@Nested
	class testSetGetString
	{
		@Test
		void sameOrg()
		{
			final ClientAndOrgId clientAndOrgId = ClientAndOrgId.ofClientAndOrg(ClientId.ofRepoId(1), OrgId.ofRepoId(1));

			sysConfigBL.setValue("name", "valueStr", clientAndOrgId.getClientId(), clientAndOrgId.getOrgId());

			assertThat(sysConfigBL.getValue("name", clientAndOrgId)).isEqualTo("valueStr");
		}

		@Test
		void setTwice_updatesTheExistingRecord_noDuplicate()
		{
			final ClientAndOrgId clientAndOrgId = ClientAndOrgId.ofClientAndOrg(ClientId.ofRepoId(1), OrgId.ofRepoId(1));

			sysConfigBL.setValue("name", "first", clientAndOrgId.getClientId(), clientAndOrgId.getOrgId());
			sysConfigBL.setValue("name", "second", clientAndOrgId.getClientId(), clientAndOrgId.getOrgId());

			assertThat(sysConfigBL.getRecordValue("name", clientAndOrgId)).contains("second");
			assertThat(queryBL.createQueryBuilder(I_AD_SysConfig.class)
					.addEqualsFilter(I_AD_SysConfig.COLUMNNAME_Name, "name")
					.create()
					.count()).isEqualTo(1);
		}

		@Test
		void setOn_System_getOn_Org1()
		{
			sysConfigBL.setValue("name", "valueStr", ClientId.SYSTEM, OrgId.ANY);

			final String value = sysConfigBL.getValue("name", ClientAndOrgId.ofClientAndOrg(ClientId.ofRepoId(1), OrgId.ofRepoId(1)));
			assertThat(value).isEqualTo("valueStr");
		}

		@Test
		void setOn_Org0_getOn_Org1()
		{
			sysConfigBL.setValue("name", "valueStr", ClientId.ofRepoId(1), OrgId.ANY);

			final String value = sysConfigBL.getValue("name", ClientAndOrgId.ofClientAndOrg(ClientId.ofRepoId(1), OrgId.ofRepoId(1)));
			assertThat(value).isEqualTo("valueStr");
		}
	}

	@Nested
	class getCommaSeparatedRepoIdAwares
	{
		private static final String NAME = "some.repoid.list";

		@Test
		void emptyOrUnset_returnsEmptySet()
		{
			// unset
			assertThat(sysConfigBL.getCommaSeparatedRepoIdAwares(NAME, DocTypeId::ofRepoIdOrNull)).isEmpty();

			sysConfigBL.setValue(NAME, "", ClientId.SYSTEM, OrgId.ANY);
			assertThat(sysConfigBL.getCommaSeparatedRepoIdAwares(NAME, DocTypeId::ofRepoIdOrNull)).isEmpty();

			// the "-" sentinel also disables the list
			sysConfigBL.setValue(NAME, "-", ClientId.SYSTEM, OrgId.ANY);
			assertThat(sysConfigBL.getCommaSeparatedRepoIdAwares(NAME, DocTypeId::ofRepoIdOrNull)).isEmpty();
		}

		@Test
		void validCsv_parsesAndTrims()
		{
			sysConfigBL.setValue(NAME, " 1000004, 540901 ,540902 ", ClientId.SYSTEM, OrgId.ANY);

			assertThat(sysConfigBL.getCommaSeparatedRepoIdAwares(NAME, DocTypeId::ofRepoIdOrNull))
					.isEqualTo(ImmutableSet.of(DocTypeId.ofRepoId(1000004), DocTypeId.ofRepoId(540901), DocTypeId.ofRepoId(540902)));
		}

		@Test
		void malformedToken_isSkipped_validOnesKept()
		{
			sysConfigBL.setValue(NAME, "1000004, not-a-number, 540901", ClientId.SYSTEM, OrgId.ANY);

			assertThat(sysConfigBL.getCommaSeparatedRepoIdAwares(NAME, DocTypeId::ofRepoIdOrNull))
					.isEqualTo(ImmutableSet.of(DocTypeId.ofRepoId(1000004), DocTypeId.ofRepoId(540901)));
		}
	}
}
