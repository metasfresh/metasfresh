package de.metas.product.impexp;

import de.metas.impexp.ImportRecordsAsyncExecutor;
import de.metas.impexp.format.ImportTableDescriptorRepository;
import de.metas.impexp.processing.DBFunctionsRepository;
import de.metas.impexp.processing.ImportOnlyBatching;
import de.metas.material.planning.ProductPlanning;
import de.metas.product.IProductPlanningSchemaBL;
import de.metas.product.ProductId;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.Mutable;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_I_Product;
import org.compiere.model.I_M_PriceList_Version;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_ProductPrice;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.assertj.core.api.Assertions.assertThat;

public class ProductImportProcessTest
{
	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		SpringContextHolder.registerJUnitBean(new DBFunctionsRepository());
		SpringContextHolder.registerJUnitBean(new ImportTableDescriptorRepository());
		SpringContextHolder.registerJUnitBean(ImportRecordsAsyncExecutor.class, Mockito.mock(ImportRecordsAsyncExecutor.class));
	}

	private I_I_Product newImportRecord(final String value, final int orgId)
	{
		final I_I_Product importRecord = newInstance(I_I_Product.class);
		importRecord.setValue(value);
		importRecord.setName(value);
		importRecord.setAD_Org_ID(orgId);
		save(importRecord);
		return importRecord;
	}

	/** the factory answers from the class marker, the process from its batch group column: both must say the same */
	@Test
	void importOnlyBatchingMarker_matchesTheProcess()
	{
		assertThat(ProductImportProcess.class.isAnnotationPresent(ImportOnlyBatching.class)).isTrue();
		assertThat(new ProductImportProcess().isImportOnlyBatchingSupported()).isTrue();
	}

	@Test
	void sameSearchKeyInDifferentOrgs_isImportedAsSeparateProducts()
	{
		final I_I_Product rowOrgA = newImportRecord("P1", 1000001);
		final I_I_Product rowOrgB = newImportRecord("P1", 1000002);

		final ProductImportProcess importProcess = new ProductImportProcess();
		final Mutable<Object> state = new Mutable<>();
		importProcess.importRecord(state, rowOrgA, false /* isInsertOnly */);
		importProcess.importRecord(state, rowOrgB, false /* isInsertOnly */);

		assertThat(rowOrgB.getM_Product_ID()).isNotEqualTo(rowOrgA.getM_Product_ID());
		assertThat(load(ProductId.ofRepoId(rowOrgA.getM_Product_ID()), I_M_Product.class).getAD_Org_ID()).isEqualTo(1000001);
		assertThat(load(ProductId.ofRepoId(rowOrgB.getM_Product_ID()), I_M_Product.class).getAD_Org_ID()).isEqualTo(1000002);
	}

	@Test
	void sameSearchKeyInSameOrg_isImportedAsOneProduct()
	{
		final I_I_Product row1 = newImportRecord("P1", 1000001);
		final I_I_Product row2 = newImportRecord("P1", 1000001);

		final ProductImportProcess importProcess = new ProductImportProcess();
		final Mutable<Object> state = new Mutable<>();
		importProcess.importRecord(state, row1, false /* isInsertOnly */);
		importProcess.importRecord(state, row2, false /* isInsertOnly */);

		assertThat(row2.getM_Product_ID()).isEqualTo(row1.getM_Product_ID());
	}

	/** Counts the calls of {@link IProductPlanningSchemaBL#createDefaultProductPlanningsForAllProducts()}. */
	private static AtomicInteger registerCountingPlanningSchemaBL()
	{
		final AtomicInteger counter = new AtomicInteger(0);
		final IProductPlanningSchemaBL productPlanningSchemaBL = Mockito.mock(IProductPlanningSchemaBL.class);
		Mockito.when(productPlanningSchemaBL.createDefaultProductPlanningsForAllProducts()).thenAnswer(invocation -> {
			counter.incrementAndGet();
			return Collections.<ProductPlanning>emptyList();
		});
		Services.registerService(IProductPlanningSchemaBL.class, productPlanningSchemaBL);
		return counter;
	}

	/** Exposes the protected {@code afterImport()} of the process. */
	private static class ProductImportProcessWithAfterImport extends ProductImportProcess
	{
		void callAfterImport()
		{
			afterImport();
		}
	}

	@Test
	void importRecord_doesNotCreatePlannings()
	{
		final AtomicInteger planningCounter = registerCountingPlanningSchemaBL();

		final I_M_PriceList_Version priceListVersion = newInstance(I_M_PriceList_Version.class);
		save(priceListVersion);
		final I_I_Product importRecord = newImportRecord("P1", 1000001);
		importRecord.setM_PriceList_Version_ID(priceListVersion.getM_PriceList_Version_ID());
		importRecord.setC_TaxCategory_ID(1000001);
		importRecord.setC_UOM_ID(1000001);
		importRecord.setPriceStd(BigDecimal.TEN);
		save(importRecord);

		final ProductImportProcess importProcess = new ProductImportProcess();
		importProcess.importRecord(new Mutable<>(), importRecord, false /* isInsertOnly */);

		// the real product-creating branch was reached, so the zero below is not vacuous
		assertThat(importRecord.getM_Product_ID()).isGreaterThan(0);
		assertThat(load(ProductId.ofRepoId(importRecord.getM_Product_ID()), I_M_Product.class).getValue()).isEqualTo("P1");
		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_M_ProductPrice.class)
						   .addEqualsFilter(I_M_ProductPrice.COLUMNNAME_M_Product_ID, importRecord.getM_Product_ID())
						   .create()
						   .count())
				.as("M_ProductPrice records of the imported product")
				.isEqualTo(1);

		assertThat(planningCounter.get()).as("default product plannings are created after the import, not per record").isZero();
	}

	@Test
	void afterImport_createsPlanningsOnce()
	{
		final AtomicInteger planningCounter = registerCountingPlanningSchemaBL();

		new ProductImportProcessWithAfterImport().callAfterImport();

		assertThat(planningCounter.get()).isEqualTo(1);
	}
}
