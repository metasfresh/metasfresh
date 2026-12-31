/*
 * #%L
 * de.metas.ui.web.base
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

package de.metas.ui.web.debug;

import de.metas.ui.web.admin.CacheRestController;
import de.metas.ui.web.session.UserSession;
import de.metas.ui.web.view.IViewsRepository;
import de.metas.ui.web.view.SqlViewFactory;
import de.metas.ui.web.window.model.DocumentCollection;
import de.metas.util.Services;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.ad.table.api.AdTableId;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.exceptions.AdempiereException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The real {@link IADTableDAO} cannot tell "unknown" in unit-test mode (it invents a table for every name),
 * so it is mocked here the way it behaves with the real dictionary: unknown name gives id -1, known names are matched ignoring case and surrounding blanks.
 */
class DebugRestControllerTableNameTest
{
	private final IADTableDAO adTableDAO = mock(IADTableDAO.class);

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
		Services.registerService(IADTableDAO.class, adTableDAO);

		when(adTableDAO.retrieveTableId(org.mockito.ArgumentMatchers.anyString())).thenReturn(-1);
		when(adTableDAO.retrieveTableId("C_BPartner")).thenReturn(291);
		when(adTableDAO.retrieveTableId("c_bpartner")).thenReturn(291);
		when(adTableDAO.retrieveTableName(AdTableId.ofRepoId(291))).thenReturn("C_BPartner");
	}

	@AfterEach
	void cleanUp()
	{
		Services.clear(); // drop the mocked IADTableDAO again (AdempiereTestHelper.init() clears the services in the same way before each test)
	}

	/** TC4 */
	@Test
	void unknownOrMalformedName_isRejected()
	{
		for (final String name : new String[] { "no_such_table", "C_BPartner WHERE 1=1; --", "C_BPartner; DROP TABLE x", "", "   " })
		{
			assertThatThrownBy(() -> DebugRestController.resolveTableName(name, adTableDAO))
					.as("name `%s`", name)
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining("Unknown table");
		}
		// a rejected name must never get as far as the name lookup
		verify(adTableDAO, never()).retrieveTableName(any(AdTableId.class));
	}

	/** TC5 */
	@Test
	void knownName_resolvesToTheDictionarySpelling()
	{
		assertThat(DebugRestController.resolveTableName("C_BPartner", adTableDAO)).isEqualTo("C_BPartner");
		assertThat(DebugRestController.resolveTableName("c_bpartner", adTableDAO)).isEqualTo("C_BPartner");
	}

	/** The endpoint itself uses the resolved name: an unknown name is rejected before anything else happens. */
	@Test
	void stressTestEndpoint_unknownTableName_isRejectedBeforeAnythingElse()
	{
		final CacheRestController cacheRestController = mock(CacheRestController.class);
		final DebugRestController controller = new DebugRestController(
				mock(UserSession.class),
				mock(DocumentCollection.class),
				mock(IViewsRepository.class),
				mock(SqlViewFactory.class),
				cacheRestController,
				mock(ObjectMapper.class));

		assertThatThrownBy(() -> controller.stressTest_massCacheInvalidation("no_such_table", 10, 1))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("Unknown table");
		verifyNoMoreInteractions(cacheRestController);
	}
}
