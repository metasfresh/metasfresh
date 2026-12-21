package de.metas.rfq.impl;

import de.metas.email.MailService;
import de.metas.rfq.RfQResponsePublisherRequest;
import de.metas.rfq.RfQResponsePublisherRequest.PublishingType;
import de.metas.rfq.exceptions.RfQPublishException;
import de.metas.rfq.model.I_C_RfQResponse;
import de.metas.rfq.impl.MailRfqResponsePublisherInstance.RfQReportType;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class MailRfqResponsePublisherInstanceTest
{
	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		SpringContextHolder.registerJUnitBean(MailService.newInstanceForUnitTesting());
	}

	@Test
	public void responseContactInactive_throwsNotFound_likeMissingContact()
	{
		final I_AD_User inactiveContact = InterfaceWrapperHelper.newInstance(I_AD_User.class);
		inactiveContact.setIsActive(false);
		inactiveContact.setEMail("inactive.contact@example.org");
		InterfaceWrapperHelper.saveRecord(inactiveContact);

		final I_C_RfQResponse rfqResponse = InterfaceWrapperHelper.newInstance(I_C_RfQResponse.class);
		rfqResponse.setAD_User_ID(inactiveContact.getAD_User_ID());
		InterfaceWrapperHelper.saveRecord(rfqResponse);

		final MailRfqResponsePublisherInstance publisher = MailRfqResponsePublisherInstance.newInstance();
		final RfQResponsePublisherRequest request = RfQResponsePublisherRequest.of(rfqResponse, PublishingType.Invitation);

		assertThatThrownBy(() -> publisher.publish(request, RfQReportType.Invitation))
				.isInstanceOf(RfQPublishException.class)
				.satisfies(e -> {
					assertThat(e.getMessage()).endsWith(": NotFound AD_User_ID");
					assertThat(e.getMessage()).doesNotContain("Email");
				});
	}
}
