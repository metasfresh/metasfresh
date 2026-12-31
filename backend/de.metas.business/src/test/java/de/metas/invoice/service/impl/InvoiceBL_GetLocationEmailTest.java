package de.metas.invoice.service.impl;

import de.metas.business.BusinessTestHelper;
import de.metas.invoice.InvoiceId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Invoice;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/*
 * #%L
 * de.metas.business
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
 * {@link InvoiceBL#getLocationEmail(InvoiceId)} takes an address only from active locations and active contacts.
 */
class InvoiceBL_GetLocationEmailTest
{
	private InvoiceBL invoiceBL;
	private I_C_BPartner partner;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		BusinessTestHelper.registerPostingServiceStandIn();
		invoiceBL = new InvoiceBL();

		partner = newInstance(I_C_BPartner.class);
		saveRecord(partner);
	}

	private I_C_BPartner_Location location(final String eMail, final boolean active)
	{
		final I_C_BPartner_Location location = newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(partner.getC_BPartner_ID());
		location.setEMail(eMail);
		location.setIsActive(active);
		saveRecord(location);
		return location;
	}

	private I_AD_User contact(final String name, final I_C_BPartner_Location location, final boolean active)
	{
		final I_AD_User user = newInstance(I_AD_User.class);
		user.setName(name);
		user.setC_BPartner_ID(partner.getC_BPartner_ID());
		user.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		user.setIsActive(active);
		saveRecord(user);
		return user;
	}

	private InvoiceId invoice(final I_C_BPartner_Location location, final I_AD_User contactOrNull)
	{
		final I_C_Invoice invoice = newInstance(I_C_Invoice.class);
		invoice.setC_BPartner_ID(partner.getC_BPartner_ID());
		invoice.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		invoice.setAD_User_ID(contactOrNull != null ? contactOrNull.getAD_User_ID() : -1);
		saveRecord(invoice);
		return InvoiceId.ofRepoId(invoice.getC_Invoice_ID());
	}

	@Test
	void getLocationEmail_activeLocation_returnsLocationEMail()
	{
		final InvoiceId invoiceId = invoice(location("location@location.test", true), null);

		assertThat(invoiceBL.getLocationEmail(invoiceId)).isEqualTo("location@location.test");
	}

	@Test
	void getLocationEmail_inactiveDocumentLocation_returnsNullWithoutError()
	{
		final InvoiceId invoiceId = invoice(location("location@location.test", false), null);

		assertThat(invoiceBL.getLocationEmail(invoiceId)).isNull();
	}

	@Test
	void getLocationEmail_inactiveStoredContactWithLocationEMail_null()
	{
		final I_C_BPartner_Location documentLocation = location(null, true);
		final I_C_BPartner_Location contactLocation = location("contact-location@location.test", true);
		final I_AD_User contactA_inactive = contact("contactA_inactive", contactLocation, false);

		assertThat(invoiceBL.getLocationEmail(invoice(documentLocation, contactA_inactive))).isNull();
	}

	@Test
	void activeContactWithoutEMail_inactiveContactLocation_null()
	{
		final I_C_BPartner_Location documentLocation = location(null, true);
		final I_C_BPartner_Location inactiveContactLocation = location("contact-location@location.test", false);
		final I_AD_User contactB_active = contact("contactB_active", inactiveContactLocation, true);

		assertThat(invoiceBL.getLocationEmail(invoice(documentLocation, contactB_active))).isNull();
	}

	@Test
	void getLocationEmail_activeContactAtActiveLocationWithEMail_returnsContactLocationEMail()
	{
		final I_C_BPartner_Location documentLocation = location(null, true);
		final I_C_BPartner_Location contactLocation = location("contact-location@location.test", true);
		final I_AD_User contactB_active = contact("contactB_active", contactLocation, true);

		assertThat(invoiceBL.getLocationEmail(invoice(documentLocation, contactB_active))).isEqualTo("contact-location@location.test");
	}
}
