package org.adempiere.inout.service.impl;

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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

import de.metas.common.util.time.SystemTime;
import de.metas.inout.InOutId;
import de.metas.inout.IInOutBL;
import de.metas.inout.impl.InOutBL;
import de.metas.interfaces.I_C_BPartner;
import de.metas.util.Services;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.wrapper.POJOWrapper;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_R_Request;
import org.compiere.model.I_R_RequestType;
import org.compiere.model.X_R_Request;
import org.compiere.util.Env;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.getTableId;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.assertj.core.api.Assertions.assertThat;

public class InOutBLTest
{
	private InOutBL inoutBL;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();

		POJOWrapper.setDefaultStrictValues(false); // we will want to return "null"

		inoutBL = new InOutBL();
		Services.registerService(IInOutBL.class, inoutBL);
	}

	@Test
	public void test_isReversal_NoReversal()
	{
		final I_M_InOut record = InterfaceWrapperHelper.create(Env.getCtx(), I_M_InOut.class, ITrx.TRXNAME_None);
		InterfaceWrapperHelper.save(record);

		Assertions.assertEquals(false, inoutBL.isReversal(record));
	}

	@Test
	public void test_isReversal_HasReversal()
	{
		final I_M_InOut record = InterfaceWrapperHelper.create(Env.getCtx(), I_M_InOut.class, ITrx.TRXNAME_None);
		InterfaceWrapperHelper.save(record);

		final I_M_InOut reversal = InterfaceWrapperHelper.create(Env.getCtx(), I_M_InOut.class, ITrx.TRXNAME_None);
		reversal.setReversal_ID(InterfaceWrapperHelper.getId(record));
		InterfaceWrapperHelper.save(reversal);

		record.setReversal_ID(InterfaceWrapperHelper.getId(reversal));
		InterfaceWrapperHelper.save(record);

		Assertions.assertEquals(false, inoutBL.isReversal(record));
		Assertions.assertEquals(true, inoutBL.isReversal(reversal));
	}

	@Test
	public void test_isReversal_SelfReferencing()
	{
		final I_M_InOut record = InterfaceWrapperHelper.create(Env.getCtx(), I_M_InOut.class, ITrx.TRXNAME_None);
		InterfaceWrapperHelper.save(record);

		record.setReversal_ID(InterfaceWrapperHelper.getId(record));
		InterfaceWrapperHelper.save(record);

		Assertions.assertThrows(AdempiereException.class, () -> inoutBL.isReversal(record));

	}

	@Test
	public void test_createRequestFromInOut()
	{
		final de.metas.inout.model.I_M_InOut inout = createInOut();

		final I_R_RequestType soRequestType = createRequestType("RequestType");

		final I_R_Request request = inoutBL.createRequestFromInOut(inout);

		assertThat(request.getAD_Org_ID()).isEqualTo(inout.getAD_Org_ID());
		assertThat(request.getR_RequestType_ID()).isEqualTo(soRequestType.getR_RequestType_ID());
		assertThat(request.getAD_Table_ID()).isEqualTo(getTableId(de.metas.inout.model.I_M_InOut.class));
		assertThat(request.getRecord_ID()).isEqualTo(inout.getM_InOut_ID());
		assertThat(request.getC_BPartner_ID()).isEqualTo(inout.getC_BPartner_ID());
		assertThat(request.getAD_User_ID()).isEqualTo(inout.getAD_User_ID());
		assertThat(request.getDateDelivered()).isEqualTo(inout.getMovementDate());
		assertThat(request.getSummary()).isEqualTo(" ");
		assertThat(request.getConfidentialType()).isEqualTo(X_R_Request.CONFIDENTIALTYPE_Internal);
		assertThat(request.getPerformanceType()).isNullOrEmpty();
	}

	private I_R_RequestType createRequestType(final String name)
	{
		final I_R_RequestType requestType = newInstance(I_R_RequestType.class);
		requestType.setName(name);
		requestType.setInternalName("A_CustomerComplaint");

		save(requestType);
		return requestType;
	}

	// getLocationEmail - rule 3: only active locations and contacts
	////////////////////////////////

	private static I_C_BPartner_Location locationWithEMail(final I_C_BPartner partner, final String eMail, final boolean active)
	{
		final I_C_BPartner_Location location = newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(partner.getC_BPartner_ID());
		location.setEMail(eMail);
		location.setIsActive(active);
		save(location);
		return location;
	}

	private de.metas.inout.model.I_M_InOut inOutOf(final I_C_BPartner partner, final I_C_BPartner_Location location, final I_AD_User contactOrNull)
	{
		final de.metas.inout.model.I_M_InOut inout = newInstance(de.metas.inout.model.I_M_InOut.class);
		inout.setC_BPartner_ID(partner.getC_BPartner_ID());
		inout.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		inout.setAD_User_ID(contactOrNull != null ? contactOrNull.getAD_User_ID() : -1);
		save(inout);
		return inout;
	}

	@Test
	public void getLocationEmail_activeLocation_returnsLocationEMail()
	{
		final I_C_BPartner partner = createPartner("partner");
		final I_C_BPartner_Location location = locationWithEMail(partner, "location@location.test", true);
		final de.metas.inout.model.I_M_InOut inout = inOutOf(partner, location, null);

		assertThat(inoutBL.getLocationEmail(InOutId.ofRepoId(inout.getM_InOut_ID()))).isEqualTo("location@location.test");
	}

	@Test
	public void getLocationEmail_inactiveDocumentLocation_returnsNullWithoutError()
	{
		final I_C_BPartner partner = createPartner("partner");
		final I_C_BPartner_Location location = locationWithEMail(partner, "location@location.test", false);
		final de.metas.inout.model.I_M_InOut inout = inOutOf(partner, location, null);

		assertThat(inoutBL.getLocationEmail(InOutId.ofRepoId(inout.getM_InOut_ID()))).isNull();
	}

	@Test
	public void getLocationEmail_inactiveStoredContactWithLocationEMail_null()
	{
		final I_C_BPartner partner = createPartner("partner");
		final I_C_BPartner_Location documentLocation = locationWithEMail(partner, null, true);
		final I_C_BPartner_Location contactLocation = locationWithEMail(partner, "contact-location@location.test", true);
		final I_AD_User contactA_inactive = createUser("contactA_inactive");
		contactA_inactive.setC_BPartner_ID(partner.getC_BPartner_ID());
		contactA_inactive.setC_BPartner_Location_ID(contactLocation.getC_BPartner_Location_ID());
		contactA_inactive.setIsActive(false);
		save(contactA_inactive);
		final de.metas.inout.model.I_M_InOut inout = inOutOf(partner, documentLocation, contactA_inactive);

		assertThat(inoutBL.getLocationEmail(InOutId.ofRepoId(inout.getM_InOut_ID()))).isNull();
	}

	private de.metas.inout.model.I_M_InOut createInOut()
	{
		final de.metas.inout.model.I_M_InOut inout = newInstance(de.metas.inout.model.I_M_InOut.class);

		inout.setIsSOTrx(true);
		inout.setC_BPartner_ID(createPartner("Partner 1").getC_BPartner_ID());
		inout.setAD_User_ID(createUser("User1").getAD_User_ID());
		inout.setMovementDate(SystemTime.asDayTimestamp());
		inout.setC_DocType_ID(createDocType().getC_DocType_ID());

		save(inout);

		return inout;
	}

	private I_C_DocType createDocType()
	{
		final I_C_DocType docType = newInstance(I_C_DocType.class);

		save(docType);
		return docType;
	}

	private org.compiere.model.I_AD_User createUser(final String name)
	{
		final org.compiere.model.I_AD_User user = newInstance(I_AD_User.class);
		user.setName(name);
		save(user);
		return user;

	}

	private I_C_BPartner createPartner(final String name)
	{
		final I_C_BPartner partner = newInstance(I_C_BPartner.class);
		partner.setName(name);
		save(partner);

		return partner;
	}
}
