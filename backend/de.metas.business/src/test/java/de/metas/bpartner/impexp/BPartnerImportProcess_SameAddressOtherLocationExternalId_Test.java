package de.metas.bpartner.impexp;

import de.metas.banking.api.BankRepository;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.service.BPartnerCreditLimitRepository;
import de.metas.bpartner.service.BPartnerPrintFormatRepository;
import de.metas.bpartner.service.IBPartnerBL;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.bpartner.service.impl.BPartnerBL;
import de.metas.impexp.ImportRecordsAsyncExecutor;
import de.metas.impexp.MockedImportRecordsAsyncExecutor;
import de.metas.impexp.format.ImportTableDescriptorRepository;
import de.metas.impexp.processing.DBFunctionsRepository;
import de.metas.user.UserRepository;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.IMutable;
import org.adempiere.util.lang.Mutable;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_I_BPartner;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A ship-to address with the same street, postcode and city as the partner's main (bill-to) address, but its own
 * {@code C_BPartner_Location_ExternalId}, is a second location: the import must not match it by address to the main location
 * and overwrite that one (it would lose its ExternalId and its bill-to flags).
 * Real case: a customer migrated from a legacy system whose ship-to address equals its customer address.
 */
public class BPartnerImportProcess_SameAddressOtherLocationExternalId_Test
{
	private Properties ctx;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		ctx = Env.getCtx();

		SpringContextHolder.registerJUnitBean(new DBFunctionsRepository());
		SpringContextHolder.registerJUnitBean(new ImportTableDescriptorRepository());
		SpringContextHolder.registerJUnitBean(ImportRecordsAsyncExecutor.class, new MockedImportRecordsAsyncExecutor());
		SpringContextHolder.registerJUnitBean(new BankRepository());
		SpringContextHolder.registerJUnitBean(new BPartnerCreditLimitRepository());
		SpringContextHolder.registerJUnitBean(new BPartnerPrintFormatRepository());

		Services.registerService(IBPartnerBL.class, new BPartnerBL(new UserRepository()));
	}

	@Test
	public void shipToWithSameAddressButOtherExternalId_isASecondLocation()
	{
		final I_I_BPartner mainRow = IBPartnerFactory.builder()
				.ctx(ctx)
				.value("G0040")
				.firstName("FN").lastName("LN")
				.address1("Main Street 5").address2("").city("Hamburg").region("").countryCode("DE")
				.billToDefaultAddress(true).shipToDefaultAddress(false)
				.locationExternalId("G0040")
				.groupValue("Standard")
				.language("de_DE")
				.build();
		final I_I_BPartner shipToRow = IBPartnerFactory.builder()
				.ctx(ctx)
				.value("G0040")
				.address1("Main Street 5").address2("").city("Hamburg").region("").countryCode("DE")
				.billToDefaultAddress(false).shipToDefaultAddress(true)
				.locationExternalId("G0040_ship_to_1")
				.groupValue("Standard")
				.language("de_DE")
				.build();

		final BPartnerImportProcess importProcess = new BPartnerImportProcess();
		importProcess.setCtx(ctx);
		final IMutable<Object> state = new Mutable<>();
		importProcess.importRecord(state, mainRow, false /* isInsertOnly */);
		importProcess.importRecord(state, shipToRow, false /* isInsertOnly */);

		assertThat(shipToRow.getC_BPartner_ID()).isEqualTo(mainRow.getC_BPartner_ID());
		final List<I_C_BPartner_Location> locations = Services.get(IBPartnerDAO.class)
				.retrieveBPartnerLocations(BPartnerId.ofRepoId(mainRow.getC_BPartner_ID()))
				.stream()
				.sorted(Comparator.comparing(I_C_BPartner_Location::getC_BPartner_Location_ID))
				.collect(Collectors.toList());

		assertThat(locations).extracting(I_C_BPartner_Location::getExternalId).containsExactly("G0040", "G0040_ship_to_1");

		final I_C_BPartner_Location main = locations.get(0);
		assertThat(main.isBillToDefault()).isTrue();
		assertThat(main.isBillTo()).isTrue();

		final I_C_BPartner_Location shipTo = locations.get(1);
		assertThat(shipTo.isBillToDefault()).isFalse();
		assertThat(shipTo.isShipToDefault()).isTrue();
	}

	@Test
	public void shipToRowBeforeMainRow_sameResult()
	{
		final I_I_BPartner shipToRow = IBPartnerFactory.builder()
				.ctx(ctx)
				.value("G0042")
				.address1("Main Street 5").address2("").city("Hamburg").region("").countryCode("DE")
				.billToDefaultAddress(false).shipToDefaultAddress(true)
				.locationExternalId("G0042_ship_to_1")
				.groupValue("Standard")
				.language("de_DE")
				.build();
		final I_I_BPartner mainRow = IBPartnerFactory.builder()
				.ctx(ctx)
				.value("G0042")
				.firstName("FN").lastName("LN")
				.address1("Main Street 5").address2("").city("Hamburg").region("").countryCode("DE")
				.billToDefaultAddress(true).shipToDefaultAddress(false)
				.locationExternalId("G0042")
				.groupValue("Standard")
				.language("de_DE")
				.build();

		final BPartnerImportProcess importProcess = new BPartnerImportProcess();
		importProcess.setCtx(ctx);
		final IMutable<Object> state = new Mutable<>();
		importProcess.importRecord(state, shipToRow, false /* isInsertOnly */);
		importProcess.importRecord(state, mainRow, false /* isInsertOnly */);

		final List<I_C_BPartner_Location> locations = Services.get(IBPartnerDAO.class)
				.retrieveBPartnerLocations(BPartnerId.ofRepoId(mainRow.getC_BPartner_ID()))
				.stream()
				.sorted(Comparator.comparing(I_C_BPartner_Location::getC_BPartner_Location_ID))
				.collect(Collectors.toList());

		assertThat(locations).extracting(I_C_BPartner_Location::getExternalId).containsExactly("G0042_ship_to_1", "G0042");
		assertThat(locations.get(1).isBillToDefault()).isTrue();
		assertThat(locations.get(0).isBillToDefault()).isFalse();
		assertThat(locations.get(0).isShipToDefault()).isTrue();
	}

	@Test
	public void sameAddressAndSameExternalId_updatesTheLocation()
	{
		final I_I_BPartner invoiceCopiesRow = IBPartnerFactory.builder()
				.ctx(ctx)
				.value("G0041")
				.address1("Harbour Street 1").address2("").city("Bremen").region("").countryCode("DE")
				.billToDefaultAddress(true).shipToDefaultAddress(true)
				.locationExternalId("G0041")
				.groupValue("Standard")
				.language("de_DE")
				.build();
		final I_I_BPartner deliveryCopiesRow = IBPartnerFactory.builder()
				.ctx(ctx)
				.value("G0041")
				.address1("Harbour Street 1").address2("").city("Bremen").region("").countryCode("DE")
				.billToDefaultAddress(true).shipToDefaultAddress(true)
				.locationExternalId("G0041")
				.groupValue("Standard")
				.language("de_DE")
				.build();

		final BPartnerImportProcess importProcess = new BPartnerImportProcess();
		importProcess.setCtx(ctx);
		final IMutable<Object> state = new Mutable<>();
		importProcess.importRecord(state, invoiceCopiesRow, false /* isInsertOnly */);
		importProcess.importRecord(state, deliveryCopiesRow, false /* isInsertOnly */);

		assertThat(Services.get(IBPartnerDAO.class).retrieveBPartnerLocations(BPartnerId.ofRepoId(invoiceCopiesRow.getC_BPartner_ID())))
				.extracting(I_C_BPartner_Location::getExternalId)
				.containsExactly("G0041");
	}

	@Test
	public void sameAddressWithoutExternalIds_stillMatchesByAddress()
	{
		final I_I_BPartner row1 = IBPartnerFactory.builder()
				.ctx(ctx)
				.value("G0030")
				.address1("street 997").address2("").city("Berlin").region("").countryCode("DE")
				.billToDefaultAddress(true).shipToDefaultAddress(true)
				.groupValue("Standard")
				.language("de_DE")
				.build();
		final I_I_BPartner row2 = IBPartnerFactory.builder()
				.ctx(ctx)
				.value("G0030")
				.address1("street 997").address2("").city("Berlin").region("").countryCode("DE")
				.billToDefaultAddress(true).shipToDefaultAddress(true)
				.groupValue("Standard")
				.language("de_DE")
				.build();

		final BPartnerImportProcess importProcess = new BPartnerImportProcess();
		importProcess.setCtx(ctx);
		final IMutable<Object> state = new Mutable<>();
		importProcess.importRecord(state, row1, false /* isInsertOnly */);
		importProcess.importRecord(state, row2, false /* isInsertOnly */);

		assertThat(Services.get(IBPartnerDAO.class).retrieveBPartnerLocations(BPartnerId.ofRepoId(row1.getC_BPartner_ID()))).hasSize(1);
	}
}
