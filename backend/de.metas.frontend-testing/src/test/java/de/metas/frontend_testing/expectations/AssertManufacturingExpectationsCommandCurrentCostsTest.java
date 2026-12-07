package de.metas.frontend_testing.expectations;

import com.google.common.collect.ImmutableList;
import de.metas.acct.api.AcctSchemaId;
import de.metas.costing.CostElementId;
import de.metas.costing.CurrentCost;
import de.metas.costing.CostElement;
import de.metas.costing.CostElementType;
import de.metas.costing.CostSegment;
import de.metas.costing.CostTypeId;
import de.metas.costing.CostingLevel;
import de.metas.costing.CostingMethod;
import de.metas.costing.CurrentCostQuery;
import de.metas.costing.impl.CostElementRepository;
import de.metas.costing.impl.CurrentCostsRepository;
import de.metas.ad_reference.ADReferenceService;
import de.metas.currency.CurrencyPrecision;
import de.metas.money.CurrencyId;
import de.metas.uom.UomId;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.compiere.model.I_C_UOM;
import de.metas.costing.ICurrentCostsRepository;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import org.adempiere.exceptions.AdempiereException;
import lombok.NonNull;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

	/** {@code CurrentCost} rows by org, like {@code M_Cost} has them; the fake repository's org filter picks from it */
	private final Map<OrgId, CurrentCost> costsByOrg = new HashMap<>();
	private ICurrentCostsRepository currentCostsRepository;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		currentCostsRepository = new CurrentCostsRepository(new CostElementRepository(ADReferenceService.newMocked()))
		{
			@Override
			public ImmutableList<CurrentCost> list(@NonNull final CurrentCostQuery query)
			{
				assertThat(query.getProductIds()).containsExactly(PRODUCT_ID);
				assertThat(query.getAcctSchemaId()).isEqualTo(ACCT_SCHEMA_ID);
				assertThat(query.getCostElementIds()).containsExactly(COST_ELEMENT_ID);
				final CurrentCost cost = costsByOrg.get(query.getOrgId());
				return cost != null ? ImmutableList.of(cost) : ImmutableList.of();
			}
		};
	}

	@Test
	public void onlyRowsOfTheOrdersOrgAreAsserted()
	{
		createCost(ORDER_ORG, "9");
		createCost(OTHER_ORG, "8");

		final List<CurrentCost> costs = retrieve();

		assertThat(costs).hasSize(1);
		assertThat(costs.get(0).getCostSegment().getOrgId()).isEqualTo(ORDER_ORG);
		assertThat(costs.get(0).getCostPrice().getOwnCostPrice().toBigDecimal()).isEqualByComparingTo("9");
	}

	@Test
	public void clientLevelRowOfOrgZeroIsKept()
	{
		createCost(OrgId.ANY, "9");

		final List<CurrentCost> costs = retrieve();

		assertThat(costs).hasSize(1);
		assertThat(costs.get(0).getCostSegment().getOrgId()).isEqualTo(OrgId.ANY);
	}

	@Test
	public void aWrongPriceInTheOrdersOrgStillFails()
	{
		createCost(ORDER_ORG, "8");

		final List<CurrentCost> costs = retrieve();

		assertThatThrownBy(() -> AssertManufacturingExpectationsCommand.assertCostsHavePrice(costs, "CP", new BigDecimal("9")))
				.isInstanceOf(AdempiereException.class);
	}

	private List<CurrentCost> retrieve()
	{
		return AssertManufacturingExpectationsCommand.retrieveCostsToAssert(currentCostsRepository, PRODUCT_ID, ACCT_SCHEMA_ID, ImmutableList.of(COST_ELEMENT_ID), ORDER_ORG);
	}

	private void createCost(final OrgId orgId, final String ownCostPrice)
	{
		final I_C_UOM uom = InterfaceWrapperHelper.newInstanceOutOfTrx(I_C_UOM.class);
		uom.setC_UOM_ID(UomId.EACH.getRepoId());

		costsByOrg.put(orgId, CurrentCost.builder()
				.costSegment(CostSegment.builder()
						.costingLevel(orgId.isAny() ? CostingLevel.Client : CostingLevel.Organization)
						.acctSchemaId(ACCT_SCHEMA_ID)
						.costTypeId(CostTypeId.ofRepoId(104))
						.clientId(ClientId.METASFRESH)
						.orgId(orgId)
						.productId(PRODUCT_ID)
						.attributeSetInstanceId(AttributeSetInstanceId.NONE)
						.build())
				.costElement(CostElement.builder()
						.id(COST_ELEMENT_ID)
						.name("Material")
						.costElementType(CostElementType.Material)
						.costingMethod(CostingMethod.StandardCosting)
						.clientId(ClientId.METASFRESH)
						.build())
				.currencyId(CurrencyId.ofRepoId(105))
				.precision(CurrencyPrecision.TWO)
				.uom(uom)
				.ownCostPrice(new BigDecimal(ownCostPrice))
				.build());
	}
}
