package org.compiere.model;

import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for C_BPartner_Location
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_C_BPartner_Location 
{

	String Table_Name = "C_BPartner_Location";

//	/** AD_Table_ID=293 */
//	int Table_ID = org.compiere.model.MTable.getTable_ID(Table_Name);


	/**
	 * Get Client.
	 * Client/Tenant for this installation.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Client_ID();

	String COLUMNNAME_AD_Client_ID = "AD_Client_ID";

	/**
	 * Set Address.
	 *
	 * <br>Type: Text
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setAddress (@Nullable java.lang.String Address);

	/**
	 * Get Address.
	 *
	 * <br>Type: Text
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getAddress();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_Address = new ModelColumn<>(I_C_BPartner_Location.class, "Address", null);
	String COLUMNNAME_Address = "Address";

	/**
	 * Set Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setAD_Org_ID (int AD_Org_ID);

	/**
	 * Get Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Org_ID();

	String COLUMNNAME_AD_Org_ID = "AD_Org_ID";

	/**
	 * Set Org Mapping.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setAD_Org_Mapping_ID (int AD_Org_Mapping_ID);

	/**
	 * Get Org Mapping.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getAD_Org_Mapping_ID();

	@Nullable org.compiere.model.I_AD_Org_Mapping getAD_Org_Mapping();

	void setAD_Org_Mapping(@Nullable org.compiere.model.I_AD_Org_Mapping AD_Org_Mapping);

	ModelColumn<I_C_BPartner_Location, org.compiere.model.I_AD_Org_Mapping> COLUMN_AD_Org_Mapping_ID = new ModelColumn<>(I_C_BPartner_Location.class, "AD_Org_Mapping_ID", org.compiere.model.I_AD_Org_Mapping.class);
	String COLUMNNAME_AD_Org_Mapping_ID = "AD_Org_Mapping_ID";

	/**
	 * Set Attention.
	 * Attention, door code or additional mandatory information for the shipping label (max. 30 characters)
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setAttention (@Nullable java.lang.String Attention);

	/**
	 * Get Attention.
	 * Attention, door code or additional mandatory information for the shipping label (max. 30 characters)
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getAttention();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_Attention = new ModelColumn<>(I_C_BPartner_Location.class, "Attention", null);
	String COLUMNNAME_Attention = "Attention";

	/**
	 * Set Partner Name.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setBPartnerName (@Nullable java.lang.String BPartnerName);

	/**
	 * Get Partner Name.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getBPartnerName();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_BPartnerName = new ModelColumn<>(I_C_BPartner_Location.class, "BPartnerName", null);
	String COLUMNNAME_BPartnerName = "BPartnerName";

	/**
	 * Set Name of BPartner 2.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setBPartnerName2 (@Nullable java.lang.String BPartnerName2);

	/**
	 * Get Name of BPartner 2.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getBPartnerName2();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_BPartnerName2 = new ModelColumn<>(I_C_BPartner_Location.class, "BPartnerName2", null);
	String COLUMNNAME_BPartnerName2 = "BPartnerName2";

	/**
	 * Set Business Partner.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setC_BPartner_ID (int C_BPartner_ID);

	/**
	 * Get Business Partner.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getC_BPartner_ID();

	String COLUMNNAME_C_BPartner_ID = "C_BPartner_ID";

	/**
	 * Set Location.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setC_BPartner_Location_ID (int C_BPartner_Location_ID);

	/**
	 * Get Location.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getC_BPartner_Location_ID();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_C_BPartner_Location_ID = new ModelColumn<>(I_C_BPartner_Location.class, "C_BPartner_Location_ID", null);
	String COLUMNNAME_C_BPartner_Location_ID = "C_BPartner_Location_ID";

	/**
	 * Set Location.
	 * Location or Address
	 *
	 * <br>Type: Location
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setC_Location_ID (int C_Location_ID);

	/**
	 * Get Location.
	 * Location or Address
	 *
	 * <br>Type: Location
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getC_Location_ID();

	org.compiere.model.I_C_Location getC_Location();

	void setC_Location(org.compiere.model.I_C_Location C_Location);

	ModelColumn<I_C_BPartner_Location, org.compiere.model.I_C_Location> COLUMN_C_Location_ID = new ModelColumn<>(I_C_BPartner_Location.class, "C_Location_ID", org.compiere.model.I_C_Location.class);
	String COLUMNNAME_C_Location_ID = "C_Location_ID";

	/**
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_Created = new ModelColumn<>(I_C_BPartner_Location.class, "Created", null);
	String COLUMNNAME_Created = "Created";

	/**
	 * Get Created By.
	 * User who created this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCreatedBy();

	String COLUMNNAME_CreatedBy = "CreatedBy";

	/**
	 * Set Sales Region.
	 * Sales coverage region
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setC_SalesRegion_ID (int C_SalesRegion_ID);

	/**
	 * Get Sales Region.
	 * Sales coverage region
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getC_SalesRegion_ID();

	@Nullable org.compiere.model.I_C_SalesRegion getC_SalesRegion();

	void setC_SalesRegion(@Nullable org.compiere.model.I_C_SalesRegion C_SalesRegion);

	ModelColumn<I_C_BPartner_Location, org.compiere.model.I_C_SalesRegion> COLUMN_C_SalesRegion_ID = new ModelColumn<>(I_C_BPartner_Location.class, "C_SalesRegion_ID", org.compiere.model.I_C_SalesRegion.class);
	String COLUMNNAME_C_SalesRegion_ID = "C_SalesRegion_ID";

	/**
	 * Set CT driver note.
	 * Note for the driver about this delivery location.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_DriverNote (@Nullable java.lang.String CT_DriverNote);

	/**
	 * Get CT driver note.
	 * Note for the driver about this delivery location.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_DriverNote();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_CT_DriverNote = new ModelColumn<>(I_C_BPartner_Location.class, "CT_DriverNote", null);
	String COLUMNNAME_CT_DriverNote = "CT_DriverNote";

	/**
	 * Set CT tour notification e-mail.
	 * E-mail address for the tour notification of this delivery location;
 takes precedence over the location e-mail and the invoice e-mail.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_TourNotificationEMail (@Nullable java.lang.String CT_TourNotificationEMail);

	/**
	 * Get CT tour notification e-mail.
	 * E-mail address for the tour notification of this delivery location;
 takes precedence over the location e-mail and the invoice e-mail.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_TourNotificationEMail();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_CT_TourNotificationEMail = new ModelColumn<>(I_C_BPartner_Location.class, "CT_TourNotificationEMail", null);
	String COLUMNNAME_CT_TourNotificationEMail = "CT_TourNotificationEMail";

	/**
	 * Set CT tour type.
	 * Tour type (night tour or day tour) in Connect-Transport.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_TourType (@Nullable java.lang.String CT_TourType);

	/**
	 * Get CT tour type.
	 * Tour type (night tour or day tour) in Connect-Transport.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_TourType();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_CT_TourType = new ModelColumn<>(I_C_BPartner_Location.class, "CT_TourType", null);
	String COLUMNNAME_CT_TourType = "CT_TourType";

	/**
	 * Set eMail.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setEMail (@Nullable java.lang.String EMail);

	/**
	 * Get eMail.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getEMail();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_EMail = new ModelColumn<>(I_C_BPartner_Location.class, "EMail", null);
	String COLUMNNAME_EMail = "EMail";

	/**
	 * Set Alternative eMail.
	 * EMail-Adresse
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setEMail2 (@Nullable java.lang.String EMail2);

	/**
	 * Get Alternative eMail.
	 * EMail-Adresse
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getEMail2();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_EMail2 = new ModelColumn<>(I_C_BPartner_Location.class, "EMail2", null);
	String COLUMNNAME_EMail2 = "EMail2";

	/**
	 * Set External ID.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setExternalId (@Nullable java.lang.String ExternalId);

	/**
	 * Get External ID.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getExternalId();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_ExternalId = new ModelColumn<>(I_C_BPartner_Location.class, "ExternalId", null);
	String COLUMNNAME_ExternalId = "ExternalId";

	/**
	 * Set Fax.
	 * Facsimile number
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setFax (@Nullable java.lang.String Fax);

	/**
	 * Get Fax.
	 * Facsimile number
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getFax();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_Fax = new ModelColumn<>(I_C_BPartner_Location.class, "Fax", null);
	String COLUMNNAME_Fax = "Fax";

	/**
	 * Set Fax2.
	 * Faxnummer
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setFax2 (@Nullable java.lang.String Fax2);

	/**
	 * Get Fax2.
	 * Faxnummer
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getFax2();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_Fax2 = new ModelColumn<>(I_C_BPartner_Location.class, "Fax2", null);
	String COLUMNNAME_Fax2 = "Fax2";

	/**
	 * Set GLN.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setGLN (@Nullable java.lang.String GLN);

	/**
	 * Get GLN.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getGLN();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_GLN = new ModelColumn<>(I_C_BPartner_Location.class, "GLN", null);
	String COLUMNNAME_GLN = "GLN";

	/**
	 * Set GLN-GCP Length.
	 * Length of the GCP (GS1 Company Prefix) in the GLN
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setGLN_GCPLength (int GLN_GCPLength);

	/**
	 * Get GLN-GCP Length.
	 * Length of the GCP (GS1 Company Prefix) in the GLN
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getGLN_GCPLength();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_GLN_GCPLength = new ModelColumn<>(I_C_BPartner_Location.class, "GLN_GCPLength", null);
	String COLUMNNAME_GLN_GCPLength = "GLN_GCPLength";

	/**
	 * Set Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsActive (boolean IsActive);

	/**
	 * Get Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isActive();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsActive = new ModelColumn<>(I_C_BPartner_Location.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set Invoice Address.
	 * Business Partner Invoice/Bill Address
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsBillTo (boolean IsBillTo);

	/**
	 * Get Invoice Address.
	 * Business Partner Invoice/Bill Address
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isBillTo();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsBillTo = new ModelColumn<>(I_C_BPartner_Location.class, "IsBillTo", null);
	String COLUMNNAME_IsBillTo = "IsBillTo";

	/**
	 * Set Is Invoice Default.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setIsBillToDefault (boolean IsBillToDefault);

	/**
	 * Get Is Invoice Default.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	boolean isBillToDefault();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsBillToDefault = new ModelColumn<>(I_C_BPartner_Location.class, "IsBillToDefault", null);
	String COLUMNNAME_IsBillToDefault = "IsBillToDefault";

	/**
	 * Set Commission address.
	 * Provisionsabrechnungen werden hierhin geschickt
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setIsCommissionTo (boolean IsCommissionTo);

	/**
	 * Get Commission address.
	 * Provisionsabrechnungen werden hierhin geschickt
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	boolean isCommissionTo();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsCommissionTo = new ModelColumn<>(I_C_BPartner_Location.class, "IsCommissionTo", null);
	String COLUMNNAME_IsCommissionTo = "IsCommissionTo";

	/**
	 * Set Provision Standard Adresse.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setIsCommissionToDefault (boolean IsCommissionToDefault);

	/**
	 * Get Provision Standard Adresse.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	boolean isCommissionToDefault();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsCommissionToDefault = new ModelColumn<>(I_C_BPartner_Location.class, "IsCommissionToDefault", null);
	String COLUMNNAME_IsCommissionToDefault = "IsCommissionToDefault";

	/**
	 * Set CT delivery allowed.
	 * The delivery location may be served via Connect-Transport.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsCT_DeliveryAllowed (boolean IsCT_DeliveryAllowed);

	/**
	 * Get CT delivery allowed.
	 * The delivery location may be served via Connect-Transport.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isCT_DeliveryAllowed();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsCT_DeliveryAllowed = new ModelColumn<>(I_C_BPartner_Location.class, "IsCT_DeliveryAllowed", null);
	String COLUMNNAME_IsCT_DeliveryAllowed = "IsCT_DeliveryAllowed";

	/**
	 * Set Default Visitor Address.
	 * Indicates whether this address is the default visitor address.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsDefaultVisitorAddress (boolean IsDefaultVisitorAddress);

	/**
	 * Get Default Visitor Address.
	 * Indicates whether this address is the default visitor address.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isDefaultVisitorAddress();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsDefaultVisitorAddress = new ModelColumn<>(I_C_BPartner_Location.class, "IsDefaultVisitorAddress", null);
	String COLUMNNAME_IsDefaultVisitorAddress = "IsDefaultVisitorAddress";

	/**
	 * Set ISDN.
	 * ISDN or modem line
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setISDN (@Nullable java.lang.String ISDN);

	/**
	 * Get ISDN.
	 * ISDN or modem line
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getISDN();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_ISDN = new ModelColumn<>(I_C_BPartner_Location.class, "ISDN", null);
	String COLUMNNAME_ISDN = "ISDN";

	/**
	 * Set One-time-address.
	 * One-time addresses are ephemeral business partner addresses created via the REST API. If an address is marked as a one-time address, it will be used when importing documents into the metafresh system. However, it is not available for selection when creating new documents in the metasfresh user interface.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsEphemeral (boolean IsEphemeral);

	/**
	 * Get One-time-address.
	 * One-time addresses are ephemeral business partner addresses created via the REST API. If an address is marked as a one-time address, it will be used when importing documents into the metafresh system. However, it is not available for selection when creating new documents in the metasfresh user interface.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isEphemeral();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsEphemeral = new ModelColumn<>(I_C_BPartner_Location.class, "IsEphemeral", null);
	String COLUMNNAME_IsEphemeral = "IsEphemeral";

	/**
	 * Set Handover Location.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsHandOverLocation (boolean IsHandOverLocation);

	/**
	 * Get Handover Location.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isHandOverLocation();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsHandOverLocation = new ModelColumn<>(I_C_BPartner_Location.class, "IsHandOverLocation", null);
	String COLUMNNAME_IsHandOverLocation = "IsHandOverLocation";

	/**
	 * Set Name editable.
	 * If unticked, then the address name is maintained by metasfresh
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsNameReadWrite (boolean IsNameReadWrite);

	/**
	 * Get Name editable.
	 * If unticked, then the address name is maintained by metasfresh
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isNameReadWrite();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsNameReadWrite = new ModelColumn<>(I_C_BPartner_Location.class, "IsNameReadWrite", null);
	String COLUMNNAME_IsNameReadWrite = "IsNameReadWrite";

	/**
	 * Set Pay-From Address.
	 * Business Partner pays from that address and we'll send dunning letters there
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsPayFrom (boolean IsPayFrom);

	/**
	 * Get Pay-From Address.
	 * Business Partner pays from that address and we'll send dunning letters there
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isPayFrom();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsPayFrom = new ModelColumn<>(I_C_BPartner_Location.class, "IsPayFrom", null);
	String COLUMNNAME_IsPayFrom = "IsPayFrom";

	/**
	 * Set Pre-Advice Required.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false (lazy loading)
	 */
	void setIsPreAdviceRequired (@Nullable java.lang.String IsPreAdviceRequired);

	/**
	 * Get Pre-Advice Required.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false (lazy loading)
	 */
	@Nullable java.lang.String getIsPreAdviceRequired();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsPreAdviceRequired = new ModelColumn<>(I_C_BPartner_Location.class, "IsPreAdviceRequired", null);
	String COLUMNNAME_IsPreAdviceRequired = "IsPreAdviceRequired";

	/**
	 * Set Remit-To Address.
	 * Business Partner payment address
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsRemitTo (boolean IsRemitTo);

	/**
	 * Get Remit-To Address.
	 * Business Partner payment address
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isRemitTo();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsRemitTo = new ModelColumn<>(I_C_BPartner_Location.class, "IsRemitTo", null);
	String COLUMNNAME_IsRemitTo = "IsRemitTo";

	/**
	 * Set Replication Lookup Default.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setIsReplicationLookupDefault (boolean IsReplicationLookupDefault);

	/**
	 * Get Replication Lookup Default.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	boolean isReplicationLookupDefault();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsReplicationLookupDefault = new ModelColumn<>(I_C_BPartner_Location.class, "IsReplicationLookupDefault", null);
	String COLUMNNAME_IsReplicationLookupDefault = "IsReplicationLookupDefault";

	/**
	 * Set Shipper Has Routingcode.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setIsShipperHasRoutingcode (boolean IsShipperHasRoutingcode);

	/**
	 * Get Shipper Has Routingcode.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	boolean isShipperHasRoutingcode();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsShipperHasRoutingcode = new ModelColumn<>(I_C_BPartner_Location.class, "IsShipperHasRoutingcode", null);
	String COLUMNNAME_IsShipperHasRoutingcode = "IsShipperHasRoutingcode";

	/**
	 * Set Ship Address.
	 * Business Partner Shipment Address
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsShipTo (boolean IsShipTo);

	/**
	 * Get Ship Address.
	 * Business Partner Shipment Address
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isShipTo();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsShipTo = new ModelColumn<>(I_C_BPartner_Location.class, "IsShipTo", null);
	String COLUMNNAME_IsShipTo = "IsShipTo";

	/**
	 * Set Is Ship To Default.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setIsShipToDefault (boolean IsShipToDefault);

	/**
	 * Get Is Ship To Default.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	boolean isShipToDefault();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsShipToDefault = new ModelColumn<>(I_C_BPartner_Location.class, "IsShipToDefault", null);
	String COLUMNNAME_IsShipToDefault = "IsShipToDefault";

	/**
	 * Set isSubscriptionTo.
	 * An diese Adresse werden Abos geschickt
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setIsSubscriptionTo (boolean IsSubscriptionTo);

	/**
	 * Get isSubscriptionTo.
	 * An diese Adresse werden Abos geschickt
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	boolean isSubscriptionTo();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsSubscriptionTo = new ModelColumn<>(I_C_BPartner_Location.class, "IsSubscriptionTo", null);
	String COLUMNNAME_IsSubscriptionTo = "IsSubscriptionTo";

	/**
	 * Set Abo Standard Adresse.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setIsSubscriptionToDefault (boolean IsSubscriptionToDefault);

	/**
	 * Get Abo Standard Adresse.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	boolean isSubscriptionToDefault();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_IsSubscriptionToDefault = new ModelColumn<>(I_C_BPartner_Location.class, "IsSubscriptionToDefault", null);
	String COLUMNNAME_IsSubscriptionToDefault = "IsSubscriptionToDefault";

	/**
	 * Set Shipper.
	 * Method or manner of product delivery
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_Shipper_ID (int M_Shipper_ID);

	/**
	 * Get Shipper.
	 * Method or manner of product delivery
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_Shipper_ID();

	@Nullable org.compiere.model.I_M_Shipper getM_Shipper();

	void setM_Shipper(@Nullable org.compiere.model.I_M_Shipper M_Shipper);

	ModelColumn<I_C_BPartner_Location, org.compiere.model.I_M_Shipper> COLUMN_M_Shipper_ID = new ModelColumn<>(I_C_BPartner_Location.class, "M_Shipper_ID", org.compiere.model.I_M_Shipper.class);
	String COLUMNNAME_M_Shipper_ID = "M_Shipper_ID";

	/**
	 * Set Routingcode.
	 *
	 * <br>Type: Table
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_Shipper_RoutingCode_ID (int M_Shipper_RoutingCode_ID);

	/**
	 * Get Routingcode.
	 *
	 * <br>Type: Table
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_Shipper_RoutingCode_ID();

	@Nullable org.compiere.model.I_M_Shipper_RoutingCode getM_Shipper_RoutingCode();

	void setM_Shipper_RoutingCode(@Nullable org.compiere.model.I_M_Shipper_RoutingCode M_Shipper_RoutingCode);

	ModelColumn<I_C_BPartner_Location, org.compiere.model.I_M_Shipper_RoutingCode> COLUMN_M_Shipper_RoutingCode_ID = new ModelColumn<>(I_C_BPartner_Location.class, "M_Shipper_RoutingCode_ID", org.compiere.model.I_M_Shipper_RoutingCode.class);
	String COLUMNNAME_M_Shipper_RoutingCode_ID = "M_Shipper_RoutingCode_ID";

	/**
	 * Set Name.
	 * Alphanumeric identifier of the entity.
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setName (java.lang.String Name);

	/**
	 * Get Name.
	 * Alphanumeric identifier of the entity.
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getName();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_Name = new ModelColumn<>(I_C_BPartner_Location.class, "Name", null);
	String COLUMNNAME_Name = "Name";

	/**
	 * Set Phone.
	 * Identifies a telephone number
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setPhone (@Nullable java.lang.String Phone);

	/**
	 * Get Phone.
	 * Identifies a telephone number
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getPhone();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_Phone = new ModelColumn<>(I_C_BPartner_Location.class, "Phone", null);
	String COLUMNNAME_Phone = "Phone";

	/**
	 * Set Phone (alternative).
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setPhone2 (@Nullable java.lang.String Phone2);

	/**
	 * Get Phone (alternative).
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getPhone2();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_Phone2 = new ModelColumn<>(I_C_BPartner_Location.class, "Phone2", null);
	String COLUMNNAME_Phone2 = "Phone2";

	/**
	 * Set Previous Address.
	 * The address that will be replaced by the current one in open sales candidates, billing candidates and flatrate terms.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setPrevious_ID (int Previous_ID);

	/**
	 * Get Previous Address.
	 * The address that will be replaced by the current one in open sales candidates, billing candidates and flatrate terms.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getPrevious_ID();

	String COLUMNNAME_Previous_ID = "Previous_ID";

	/**
	 * Set Setup Place No..
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setSetup_Place_No (@Nullable java.lang.String Setup_Place_No);

	/**
	 * Get Setup Place No..
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getSetup_Place_No();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_Setup_Place_No = new ModelColumn<>(I_C_BPartner_Location.class, "Setup_Place_No", null);
	String COLUMNNAME_Setup_Place_No = "Setup_Place_No";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_Updated = new ModelColumn<>(I_C_BPartner_Location.class, "Updated", null);
	String COLUMNNAME_Updated = "Updated";

	/**
	 * Get Updated By.
	 * User who updated this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getUpdatedBy();

	String COLUMNNAME_UpdatedBy = "UpdatedBy";

	/**
	 * Set Valid From.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setValidFrom (@Nullable java.sql.Timestamp ValidFrom);

	/**
	 * Get Valid From.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getValidFrom();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_ValidFrom = new ModelColumn<>(I_C_BPartner_Location.class, "ValidFrom", null);
	String COLUMNNAME_ValidFrom = "ValidFrom";

	/**
	 * Set VAT ID.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setVATaxID (@Nullable java.lang.String VATaxID);

	/**
	 * Get VAT ID.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getVATaxID();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_VATaxID = new ModelColumn<>(I_C_BPartner_Location.class, "VATaxID", null);
	String COLUMNNAME_VATaxID = "VATaxID";

	/**
	 * Set VAT-ID Last Checked On.
	 * Point in time of the most recent VAT-ID check (request or response).
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setVATaxIDCheckedAt (@Nullable java.sql.Timestamp VATaxIDCheckedAt);

	/**
	 * Get VAT-ID Last Checked On.
	 * Point in time of the most recent VAT-ID check (request or response).
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getVATaxIDCheckedAt();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_VATaxIDCheckedAt = new ModelColumn<>(I_C_BPartner_Location.class, "VATaxIDCheckedAt", null);
	String COLUMNNAME_VATaxIDCheckedAt = "VATaxIDCheckedAt";

	/**
	 * Set VAT-ID Check Log.
	 * Log of individual VAT-ID online check attempts against VIES.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setVATaxID_CheckLog_ID (int VATaxID_CheckLog_ID);

	/**
	 * Get VAT-ID Check Log.
	 * Log of individual VAT-ID online check attempts against VIES.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getVATaxID_CheckLog_ID();

	@Nullable org.compiere.model.I_VATaxID_CheckLog getVATaxID_CheckLog();

	void setVATaxID_CheckLog(@Nullable org.compiere.model.I_VATaxID_CheckLog VATaxID_CheckLog);

	ModelColumn<I_C_BPartner_Location, org.compiere.model.I_VATaxID_CheckLog> COLUMN_VATaxID_CheckLog_ID = new ModelColumn<>(I_C_BPartner_Location.class, "VATaxID_CheckLog_ID", org.compiere.model.I_VATaxID_CheckLog.class);
	String COLUMNNAME_VATaxID_CheckLog_ID = "VATaxID_CheckLog_ID";

	/**
	 * Set VAT-ID Last Attempted On.
	 * Point in time of the most recent VAT-ID check attempt, regardless of outcome (internal scheduling only).
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setVATaxIDLastAttemptedAt (@Nullable java.sql.Timestamp VATaxIDLastAttemptedAt);

	/**
	 * Get VAT-ID Last Attempted On.
	 * Point in time of the most recent VAT-ID check attempt, regardless of outcome (internal scheduling only).
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getVATaxIDLastAttemptedAt();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_VATaxIDLastAttemptedAt = new ModelColumn<>(I_C_BPartner_Location.class, "VATaxIDLastAttemptedAt", null);
	String COLUMNNAME_VATaxIDLastAttemptedAt = "VATaxIDLastAttemptedAt";

	/**
	 * Set VAT-ID Check Status.
	 * Result of the VAT-ID check.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setVATaxIDStatus (java.lang.String VATaxIDStatus);

	/**
	 * Get VAT-ID Check Status.
	 * Result of the VAT-ID check.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getVATaxIDStatus();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_VATaxIDStatus = new ModelColumn<>(I_C_BPartner_Location.class, "VATaxIDStatus", null);
	String COLUMNNAME_VATaxIDStatus = "VATaxIDStatus";

	/**
	 * Set Visitors Address.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setVisitorsAddress (boolean VisitorsAddress);

	/**
	 * Get Visitors Address.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isVisitorsAddress();

	ModelColumn<I_C_BPartner_Location, Object> COLUMN_VisitorsAddress = new ModelColumn<>(I_C_BPartner_Location.class, "VisitorsAddress", null);
	String COLUMNNAME_VisitorsAddress = "VisitorsAddress";
}
