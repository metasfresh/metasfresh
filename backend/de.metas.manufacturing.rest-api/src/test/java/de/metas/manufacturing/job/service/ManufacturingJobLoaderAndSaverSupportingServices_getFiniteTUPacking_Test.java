package de.metas.manufacturing.job.service;

import de.metas.bpartner.BPartnerId;
import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HUPIItemProduct;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.I_M_HU_PI_Version;
import de.metas.handlingunits.model.X_M_HU_PI_Item;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.product.ProductId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.function.Consumer;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The packing of a TU which the app offers for a product, customer and date.
 */
class ManufacturingJobLoaderAndSaverSupportingServices_getFiniteTUPacking_Test
{
	private final BPartnerId customerId = BPartnerId.ofRepoId(11);
	private final BPartnerId otherCustomerId = BPartnerId.ofRepoId(12);
	private final ZonedDateTime date = ZonedDateTime.parse("2022-06-01T10:00:00+02:00");

	private ManufacturingJobLoaderAndSaverSupportingServices supportingServices;
	private I_C_UOM uom;
	private ProductId productId;
	private HuPackingInstructionsId tuPIId;
	private int materialItemId;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		supportingServices = ManufacturingJobLoaderAndSaverSupportingServices.newInstanceForUnitTesting();
		uom = BusinessTestHelper.createUomKg();
		productId = BusinessTestHelper.createProductId("product", uom);

		final I_M_HU_PI pi = newInstance(I_M_HU_PI.class);
		saveRecord(pi);
		tuPIId = HuPackingInstructionsId.ofRepoId(pi.getM_HU_PI_ID());

		final I_M_HU_PI_Version version = newInstance(I_M_HU_PI_Version.class);
		version.setM_HU_PI_ID(tuPIId.getRepoId());
		version.setHU_UnitType(X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		version.setIsCurrent(true);
		saveRecord(version);

		final I_M_HU_PI_Item item = newInstance(I_M_HU_PI_Item.class);
		item.setM_HU_PI_Version_ID(version.getM_HU_PI_Version_ID());
		item.setItemType(X_M_HU_PI_Item.ITEMTYPE_Material);
		saveRecord(item);
		materialItemId = item.getM_HU_PI_Item_ID();
	}

	@Test
	void packingWithoutPartner()
	{
		final HUPIItemProductId packingId = createPacking(p -> {});

		assertThat(lookup(customerId)).contains(packingId);
		assertThat(lookup(null)).contains(packingId);
	}

	@Test
	void packingOfTheCustomer_beforeTheOneWithoutPartner()
	{
		createPacking(p -> {});
		final HUPIItemProductId packingId = createPacking(p -> p.setC_BPartner_ID(customerId.getRepoId()));

		assertThat(lookup(customerId)).contains(packingId);
	}

	@Test
	void packingOfAnotherPartner_notUsed()
	{
		createPacking(p -> p.setC_BPartner_ID(otherCustomerId.getRepoId()));

		assertThat(lookup(customerId)).isEmpty();
		assertThat(lookup(null)).isEmpty();
	}

	@Test
	void packingForAnyProductBesideAFiniteOne_theFiniteOneOfTheProduct()
	{
		createPacking(p -> {
			p.setM_Product_ID(-1);
			p.setIsAllowAnyProduct(true);
			p.setIsDefaultForProduct(true);
		});
		final HUPIItemProductId packingId = createPacking(p -> {});

		assertThat(lookup(customerId)).contains(packingId);
	}

	@Test
	void notValidAtTheDate_empty()
	{
		createPacking(p -> p.setValidFrom(Timestamp.from(date.plusDays(1).toInstant())));
		createPacking(p -> p.setValidTo(Timestamp.from(date.minusDays(1).toInstant())));

		assertThat(lookup(customerId)).isEmpty();
	}

	@Test
	void unlimitedCapacity_empty()
	{
		createPacking(p -> p.setIsInfiniteCapacity(true));

		assertThat(lookup(customerId)).isEmpty();
	}

	@Test
	void noPacking_empty()
	{
		assertThat(lookup(customerId)).isEmpty();
	}

	private Optional<HUPIItemProductId> lookup(@Nullable final BPartnerId bpartnerId)
	{
		return supportingServices.getFiniteTUPacking(tuPIId, productId, bpartnerId, date)
				.map(HUPIItemProduct::getId);
	}

	private HUPIItemProductId createPacking(final Consumer<I_M_HU_PI_Item_Product> customizer)
	{
		final I_M_HU_PI_Item_Product packing = newInstance(I_M_HU_PI_Item_Product.class);
		packing.setM_HU_PI_Item_ID(materialItemId);
		packing.setM_Product_ID(productId.getRepoId());
		packing.setQty(BigDecimal.TEN);
		packing.setC_UOM_ID(uom.getC_UOM_ID());
		packing.setValidFrom(Timestamp.valueOf("2000-01-01 00:00:00"));
		customizer.accept(packing);
		saveRecord(packing);
		return HUPIItemProductId.ofRepoId(packing.getM_HU_PI_Item_Product_ID());
	}
}
