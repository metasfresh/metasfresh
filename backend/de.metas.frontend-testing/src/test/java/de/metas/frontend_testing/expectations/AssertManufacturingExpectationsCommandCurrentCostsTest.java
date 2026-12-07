package de.metas.frontend_testing.expectations;

import com.google.common.collect.ImmutableList;
import de.metas.acct.api.AcctSchemaId;
import de.metas.costing.CostElementId;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_M_Cost;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/*
 * #%L
 * de.metas.frontend-testing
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

/**
 * Which {@code M_Cost} rows the {@code currentCostPrices} manufacturing expectation checks:
 * an order books only its own org's row (one row per org under {@code CostingLevel} O), or the org-0 row (client level).
 */
public class AssertManufacturingExpectationsCommandCurrentCostsTest
{
	private static final OrgId ORDER_ORG = OrgId.ofRepoId(1000000);
	private static final OrgId OTHER_ORG = OrgId.ofRepoId(1000001);
	private static final ProductId PRODUCT_ID = ProductId.ofRepoId(101);
	private static final AcctSchemaId ACCT_SCHEMA_ID = AcctSchemaId.ofRepoId(102);
	private static final CostElementId COST_ELEMENT_ID = CostElementId.ofRepoId(103);

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	public void onlyRowsOfTheOrdersOrgAreAsserted()
	{
		createCost(ORDER_ORG, "9");
		createCost(OTHER_ORG, "8");

		final List<I_M_Cost> costs = retrieve();

		assertThat(costs).hasSize(1);
		assertThat(costs.get(0).getAD_Org_ID()).isEqualTo(ORDER_ORG.getRepoId());
		assertThat(costs.get(0).getCurrentCostPrice()).isEqualByComparingTo("9");
	}

	@Test
	public void clientLevelRowOfOrgZeroIsKept()
	{
		createCost(OrgId.ANY, "9");

		final List<I_M_Cost> costs = retrieve();

		assertThat(costs).hasSize(1);
		assertThat(costs.get(0).getAD_Org_ID()).isEqualTo(OrgId.ANY.getRepoId());
	}

	@Test
	public void aWrongPriceInTheOrdersOrgStillFails()
	{
		createCost(ORDER_ORG, "8");

		final List<I_M_Cost> costs = retrieve();

		assertThatThrownBy(() -> AssertManufacturingExpectationsCommand.assertCostsHavePrice(costs, "CP", new BigDecimal("9")))
				.isInstanceOf(AdempiereException.class);
	}

	private static List<I_M_Cost> retrieve()
	{
		return AssertManufacturingExpectationsCommand.retrieveCostsToAssert(PRODUCT_ID, ACCT_SCHEMA_ID, ImmutableList.of(COST_ELEMENT_ID), ORDER_ORG);
	}

	private static void createCost(final OrgId orgId, final String currentCostPrice)
	{
		final I_M_Cost cost = InterfaceWrapperHelper.newInstance(I_M_Cost.class);
		cost.setAD_Org_ID(orgId.getRepoId());
		cost.setM_Product_ID(PRODUCT_ID.getRepoId());
		cost.setC_AcctSchema_ID(ACCT_SCHEMA_ID.getRepoId());
		cost.setM_CostElement_ID(COST_ELEMENT_ID.getRepoId());
		cost.setCurrentCostPrice(new BigDecimal(currentCostPrice));
		InterfaceWrapperHelper.saveRecord(cost);
	}
}
