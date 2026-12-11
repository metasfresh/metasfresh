// Generated Model - DO NOT CHANGE
package org.compiere.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for C_BPartner_Location
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_C_BPartner_Location extends org.compiere.model.PO implements I_C_BPartner_Location, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = -1114079908L;

    /** Standard Constructor */
    public X_C_BPartner_Location (final Properties ctx, final int C_BPartner_Location_ID, @Nullable final String trxName)
    {
      super (ctx, C_BPartner_Location_ID, trxName);
    }

    /** Load Constructor */
    public X_C_BPartner_Location (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
    {
      super (ctx, rs, trxName);
    }


	/** Load Meta Data */
	@Override
	protected org.compiere.model.POInfo initPO(final Properties ctx)
	{
		return org.compiere.model.POInfo.getPOInfo(Table_Name);
	}

	@Override
	public void setAddress (final @Nullable java.lang.String Address)
	{
		set_Value (COLUMNNAME_Address, Address);
	}

	@Override
	public java.lang.String getAddress() 
	{
		return get_ValueAsString(COLUMNNAME_Address);
	}

	@Override
	public org.compiere.model.I_AD_Org_Mapping getAD_Org_Mapping()
	{
		return get_ValueAsPO(COLUMNNAME_AD_Org_Mapping_ID, org.compiere.model.I_AD_Org_Mapping.class);
	}

	@Override
	public void setAD_Org_Mapping(final org.compiere.model.I_AD_Org_Mapping AD_Org_Mapping)
	{
		set_ValueFromPO(COLUMNNAME_AD_Org_Mapping_ID, org.compiere.model.I_AD_Org_Mapping.class, AD_Org_Mapping);
	}

	@Override
	public void setAD_Org_Mapping_ID (final int AD_Org_Mapping_ID)
	{
		if (AD_Org_Mapping_ID < 1) 
			set_Value (COLUMNNAME_AD_Org_Mapping_ID, null);
		else 
			set_Value (COLUMNNAME_AD_Org_Mapping_ID, AD_Org_Mapping_ID);
	}

	@Override
	public int getAD_Org_Mapping_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_AD_Org_Mapping_ID);
	}

	@Override
	public void setAttention (final @Nullable java.lang.String Attention)
	{
		set_Value (COLUMNNAME_Attention, Attention);
	}

	@Override
	public java.lang.String getAttention() 
	{
		return get_ValueAsString(COLUMNNAME_Attention);
	}

	@Override
	public void setBPartnerName (final @Nullable java.lang.String BPartnerName)
	{
		set_Value (COLUMNNAME_BPartnerName, BPartnerName);
	}

	@Override
	public java.lang.String getBPartnerName() 
	{
		return get_ValueAsString(COLUMNNAME_BPartnerName);
	}

	@Override
	public void setBPartnerName2 (final @Nullable java.lang.String BPartnerName2)
	{
		set_Value (COLUMNNAME_BPartnerName2, BPartnerName2);
	}

	@Override
	public java.lang.String getBPartnerName2() 
	{
		return get_ValueAsString(COLUMNNAME_BPartnerName2);
	}

	@Override
	public void setC_BPartner_ID (final int C_BPartner_ID)
	{
		if (C_BPartner_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_C_BPartner_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_C_BPartner_ID, C_BPartner_ID);
	}

	@Override
	public int getC_BPartner_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_C_BPartner_ID);
	}

	@Override
	public void setC_BPartner_Location_ID (final int C_BPartner_Location_ID)
	{
		if (C_BPartner_Location_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_C_BPartner_Location_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_C_BPartner_Location_ID, C_BPartner_Location_ID);
	}

	@Override
	public int getC_BPartner_Location_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_C_BPartner_Location_ID);
	}

	@Override
	public org.compiere.model.I_C_Location getC_Location()
	{
		return get_ValueAsPO(COLUMNNAME_C_Location_ID, org.compiere.model.I_C_Location.class);
	}

	@Override
	public void setC_Location(final org.compiere.model.I_C_Location C_Location)
	{
		set_ValueFromPO(COLUMNNAME_C_Location_ID, org.compiere.model.I_C_Location.class, C_Location);
	}

	@Override
	public void setC_Location_ID (final int C_Location_ID)
	{
		if (C_Location_ID < 1) 
			set_Value (COLUMNNAME_C_Location_ID, null);
		else 
			set_Value (COLUMNNAME_C_Location_ID, C_Location_ID);
	}

	@Override
	public int getC_Location_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_C_Location_ID);
	}

	@Override
	public org.compiere.model.I_C_SalesRegion getC_SalesRegion()
	{
		return get_ValueAsPO(COLUMNNAME_C_SalesRegion_ID, org.compiere.model.I_C_SalesRegion.class);
	}

	@Override
	public void setC_SalesRegion(final org.compiere.model.I_C_SalesRegion C_SalesRegion)
	{
		set_ValueFromPO(COLUMNNAME_C_SalesRegion_ID, org.compiere.model.I_C_SalesRegion.class, C_SalesRegion);
	}

	@Override
	public void setC_SalesRegion_ID (final int C_SalesRegion_ID)
	{
		if (C_SalesRegion_ID < 1) 
			set_Value (COLUMNNAME_C_SalesRegion_ID, null);
		else 
			set_Value (COLUMNNAME_C_SalesRegion_ID, C_SalesRegion_ID);
	}

	@Override
	public int getC_SalesRegion_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_C_SalesRegion_ID);
	}

	@Override
	public void setCT_DriverNote (final @Nullable java.lang.String CT_DriverNote)
	{
		set_Value (COLUMNNAME_CT_DriverNote, CT_DriverNote);
	}

	@Override
	public java.lang.String getCT_DriverNote() 
	{
		return get_ValueAsString(COLUMNNAME_CT_DriverNote);
	}

	@Override
	public void setCT_TourNotificationEMail (final @Nullable java.lang.String CT_TourNotificationEMail)
	{
		set_Value (COLUMNNAME_CT_TourNotificationEMail, CT_TourNotificationEMail);
	}

	@Override
	public java.lang.String getCT_TourNotificationEMail() 
	{
		return get_ValueAsString(COLUMNNAME_CT_TourNotificationEMail);
	}

	/** 
	 * CT_TourType AD_Reference_ID=542162
	 * Reference name: CT Tour Type
	 */
	public static final int CT_TOURTYPE_AD_Reference_ID=542162;
	/** N = N */
	public static final String CT_TOURTYPE_N = "N";
	/** T = T */
	public static final String CT_TOURTYPE_T = "T";
	@Override
	public void setCT_TourType (final @Nullable java.lang.String CT_TourType)
	{
		set_Value (COLUMNNAME_CT_TourType, CT_TourType);
	}

	@Override
	public java.lang.String getCT_TourType() 
	{
		return get_ValueAsString(COLUMNNAME_CT_TourType);
	}

	@Override
	public void setEMail (final @Nullable java.lang.String EMail)
	{
		set_Value (COLUMNNAME_EMail, EMail);
	}

	@Override
	public java.lang.String getEMail() 
	{
		return get_ValueAsString(COLUMNNAME_EMail);
	}

	@Override
	public void setEMail2 (final @Nullable java.lang.String EMail2)
	{
		set_Value (COLUMNNAME_EMail2, EMail2);
	}

	@Override
	public java.lang.String getEMail2() 
	{
		return get_ValueAsString(COLUMNNAME_EMail2);
	}

	@Override
	public void setExternalId (final @Nullable java.lang.String ExternalId)
	{
		set_Value (COLUMNNAME_ExternalId, ExternalId);
	}

	@Override
	public java.lang.String getExternalId() 
	{
		return get_ValueAsString(COLUMNNAME_ExternalId);
	}

	@Override
	public void setFax (final @Nullable java.lang.String Fax)
	{
		set_Value (COLUMNNAME_Fax, Fax);
	}

	@Override
	public java.lang.String getFax() 
	{
		return get_ValueAsString(COLUMNNAME_Fax);
	}

	@Override
	public void setFax2 (final @Nullable java.lang.String Fax2)
	{
		set_Value (COLUMNNAME_Fax2, Fax2);
	}

	@Override
	public java.lang.String getFax2() 
	{
		return get_ValueAsString(COLUMNNAME_Fax2);
	}

	@Override
	public void setGLN (final @Nullable java.lang.String GLN)
	{
		set_Value (COLUMNNAME_GLN, GLN);
	}

	@Override
	public java.lang.String getGLN() 
	{
		return get_ValueAsString(COLUMNNAME_GLN);
	}

	@Override
	public void setGLN_GCPLength (final int GLN_GCPLength)
	{
		set_Value (COLUMNNAME_GLN_GCPLength, GLN_GCPLength);
	}

	@Override
	public int getGLN_GCPLength() 
	{
		return get_ValueAsInt(COLUMNNAME_GLN_GCPLength);
	}

	@Override
	public void setIsBillTo (final boolean IsBillTo)
	{
		set_Value (COLUMNNAME_IsBillTo, IsBillTo);
	}

	@Override
	public boolean isBillTo() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsBillTo);
	}

	@Override
	public void setIsBillToDefault (final boolean IsBillToDefault)
	{
		set_Value (COLUMNNAME_IsBillToDefault, IsBillToDefault);
	}

	@Override
	public boolean isBillToDefault() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsBillToDefault);
	}

	@Override
	public void setIsCommissionTo (final boolean IsCommissionTo)
	{
		set_Value (COLUMNNAME_IsCommissionTo, IsCommissionTo);
	}

	@Override
	public boolean isCommissionTo() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsCommissionTo);
	}

	@Override
	public void setIsCommissionToDefault (final boolean IsCommissionToDefault)
	{
		set_Value (COLUMNNAME_IsCommissionToDefault, IsCommissionToDefault);
	}

	@Override
	public boolean isCommissionToDefault() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsCommissionToDefault);
	}

	@Override
	public void setIsCT_DeliveryAllowed (final boolean IsCT_DeliveryAllowed)
	{
		set_Value (COLUMNNAME_IsCT_DeliveryAllowed, IsCT_DeliveryAllowed);
	}

	@Override
	public boolean isCT_DeliveryAllowed() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsCT_DeliveryAllowed);
	}

	@Override
	public void setIsDefaultVisitorAddress (final boolean IsDefaultVisitorAddress)
	{
		set_Value (COLUMNNAME_IsDefaultVisitorAddress, IsDefaultVisitorAddress);
	}

	@Override
	public boolean isDefaultVisitorAddress() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsDefaultVisitorAddress);
	}

	@Override
	public void setISDN (final @Nullable java.lang.String ISDN)
	{
		set_Value (COLUMNNAME_ISDN, ISDN);
	}

	@Override
	public java.lang.String getISDN() 
	{
		return get_ValueAsString(COLUMNNAME_ISDN);
	}

	@Override
	public void setIsEphemeral (final boolean IsEphemeral)
	{
		set_Value (COLUMNNAME_IsEphemeral, IsEphemeral);
	}

	@Override
	public boolean isEphemeral() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsEphemeral);
	}

	@Override
	public void setIsHandOverLocation (final boolean IsHandOverLocation)
	{
		set_Value (COLUMNNAME_IsHandOverLocation, IsHandOverLocation);
	}

	@Override
	public boolean isHandOverLocation() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsHandOverLocation);
	}

	@Override
	public void setIsNameReadWrite (final boolean IsNameReadWrite)
	{
		set_Value (COLUMNNAME_IsNameReadWrite, IsNameReadWrite);
	}

	@Override
	public boolean isNameReadWrite() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsNameReadWrite);
	}

	@Override
	public void setIsPayFrom (final boolean IsPayFrom)
	{
		set_Value (COLUMNNAME_IsPayFrom, IsPayFrom);
	}

	@Override
	public boolean isPayFrom() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsPayFrom);
	}

	/** 
	 * IsPreAdviceRequired AD_Reference_ID=319
	 * Reference name: _YesNo
	 */
	public static final int ISPREADVICEREQUIRED_AD_Reference_ID=319;
	/** Yes = Y */
	public static final String ISPREADVICEREQUIRED_Yes = "Y";
	/** No = N */
	public static final String ISPREADVICEREQUIRED_No = "N";
	@Override
	public void setIsPreAdviceRequired (final @Nullable java.lang.String IsPreAdviceRequired)
	{
		set_Value (COLUMNNAME_IsPreAdviceRequired, IsPreAdviceRequired);
	}

	@Override
	public java.lang.String getIsPreAdviceRequired() 
	{
		return get_ValueAsString(COLUMNNAME_IsPreAdviceRequired);
	}

	@Override
	public void setIsRemitTo (final boolean IsRemitTo)
	{
		set_Value (COLUMNNAME_IsRemitTo, IsRemitTo);
	}

	@Override
	public boolean isRemitTo() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsRemitTo);
	}

	@Override
	public void setIsReplicationLookupDefault (final boolean IsReplicationLookupDefault)
	{
		set_Value (COLUMNNAME_IsReplicationLookupDefault, IsReplicationLookupDefault);
	}

	@Override
	public boolean isReplicationLookupDefault() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsReplicationLookupDefault);
	}

	@Override
	public void setIsShipperHasRoutingcode (final boolean IsShipperHasRoutingcode)
	{
		throw new IllegalArgumentException ("IsShipperHasRoutingcode is virtual column");	}

	@Override
	public boolean isShipperHasRoutingcode() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsShipperHasRoutingcode);
	}

	@Override
	public void setIsShipTo (final boolean IsShipTo)
	{
		set_Value (COLUMNNAME_IsShipTo, IsShipTo);
	}

	@Override
	public boolean isShipTo() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsShipTo);
	}

	@Override
	public void setIsShipToDefault (final boolean IsShipToDefault)
	{
		set_Value (COLUMNNAME_IsShipToDefault, IsShipToDefault);
	}

	@Override
	public boolean isShipToDefault() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsShipToDefault);
	}

	@Override
	public void setIsSubscriptionTo (final boolean IsSubscriptionTo)
	{
		set_Value (COLUMNNAME_IsSubscriptionTo, IsSubscriptionTo);
	}

	@Override
	public boolean isSubscriptionTo() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsSubscriptionTo);
	}

	@Override
	public void setIsSubscriptionToDefault (final boolean IsSubscriptionToDefault)
	{
		set_Value (COLUMNNAME_IsSubscriptionToDefault, IsSubscriptionToDefault);
	}

	@Override
	public boolean isSubscriptionToDefault() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsSubscriptionToDefault);
	}

	@Override
	public org.compiere.model.I_M_Shipper getM_Shipper()
	{
		return get_ValueAsPO(COLUMNNAME_M_Shipper_ID, org.compiere.model.I_M_Shipper.class);
	}

	@Override
	public void setM_Shipper(final org.compiere.model.I_M_Shipper M_Shipper)
	{
		set_ValueFromPO(COLUMNNAME_M_Shipper_ID, org.compiere.model.I_M_Shipper.class, M_Shipper);
	}

	@Override
	public void setM_Shipper_ID (final int M_Shipper_ID)
	{
		if (M_Shipper_ID < 1) 
			set_Value (COLUMNNAME_M_Shipper_ID, null);
		else 
			set_Value (COLUMNNAME_M_Shipper_ID, M_Shipper_ID);
	}

	@Override
	public int getM_Shipper_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Shipper_ID);
	}

	@Override
	public org.compiere.model.I_M_Shipper_RoutingCode getM_Shipper_RoutingCode()
	{
		return get_ValueAsPO(COLUMNNAME_M_Shipper_RoutingCode_ID, org.compiere.model.I_M_Shipper_RoutingCode.class);
	}

	@Override
	public void setM_Shipper_RoutingCode(final org.compiere.model.I_M_Shipper_RoutingCode M_Shipper_RoutingCode)
	{
		set_ValueFromPO(COLUMNNAME_M_Shipper_RoutingCode_ID, org.compiere.model.I_M_Shipper_RoutingCode.class, M_Shipper_RoutingCode);
	}

	@Override
	public void setM_Shipper_RoutingCode_ID (final int M_Shipper_RoutingCode_ID)
	{
		if (M_Shipper_RoutingCode_ID < 1) 
			set_Value (COLUMNNAME_M_Shipper_RoutingCode_ID, null);
		else 
			set_Value (COLUMNNAME_M_Shipper_RoutingCode_ID, M_Shipper_RoutingCode_ID);
	}

	@Override
	public int getM_Shipper_RoutingCode_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Shipper_RoutingCode_ID);
	}

	@Override
	public void setName (final java.lang.String Name)
	{
		set_Value (COLUMNNAME_Name, Name);
	}

	@Override
	public java.lang.String getName() 
	{
		return get_ValueAsString(COLUMNNAME_Name);
	}

	@Override
	public void setPhone (final @Nullable java.lang.String Phone)
	{
		set_Value (COLUMNNAME_Phone, Phone);
	}

	@Override
	public java.lang.String getPhone() 
	{
		return get_ValueAsString(COLUMNNAME_Phone);
	}

	@Override
	public void setPhone2 (final @Nullable java.lang.String Phone2)
	{
		set_Value (COLUMNNAME_Phone2, Phone2);
	}

	@Override
	public java.lang.String getPhone2() 
	{
		return get_ValueAsString(COLUMNNAME_Phone2);
	}

	@Override
	public void setPrevious_ID (final int Previous_ID)
	{
		if (Previous_ID < 1) 
			set_Value (COLUMNNAME_Previous_ID, null);
		else 
			set_Value (COLUMNNAME_Previous_ID, Previous_ID);
	}

	@Override
	public int getPrevious_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_Previous_ID);
	}

	@Override
	public void setSetup_Place_No (final @Nullable java.lang.String Setup_Place_No)
	{
		set_Value (COLUMNNAME_Setup_Place_No, Setup_Place_No);
	}

	@Override
	public java.lang.String getSetup_Place_No() 
	{
		return get_ValueAsString(COLUMNNAME_Setup_Place_No);
	}

	@Override
	public void setValidFrom (final @Nullable java.sql.Timestamp ValidFrom)
	{
		set_Value (COLUMNNAME_ValidFrom, ValidFrom);
	}

	@Override
	public java.sql.Timestamp getValidFrom() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_ValidFrom);
	}

	@Override
	public void setVATaxID (final @Nullable java.lang.String VATaxID)
	{
		set_Value (COLUMNNAME_VATaxID, VATaxID);
	}

	@Override
	public java.lang.String getVATaxID() 
	{
		return get_ValueAsString(COLUMNNAME_VATaxID);
	}

	@Override
	public void setVATaxIDCheckedAt (final @Nullable java.sql.Timestamp VATaxIDCheckedAt)
	{
		set_Value (COLUMNNAME_VATaxIDCheckedAt, VATaxIDCheckedAt);
	}

	@Override
	public java.sql.Timestamp getVATaxIDCheckedAt() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_VATaxIDCheckedAt);
	}

	@Override
	public org.compiere.model.I_VATaxID_CheckLog getVATaxID_CheckLog()
	{
		return get_ValueAsPO(COLUMNNAME_VATaxID_CheckLog_ID, org.compiere.model.I_VATaxID_CheckLog.class);
	}

	@Override
	public void setVATaxID_CheckLog(final org.compiere.model.I_VATaxID_CheckLog VATaxID_CheckLog)
	{
		set_ValueFromPO(COLUMNNAME_VATaxID_CheckLog_ID, org.compiere.model.I_VATaxID_CheckLog.class, VATaxID_CheckLog);
	}

	@Override
	public void setVATaxID_CheckLog_ID (final int VATaxID_CheckLog_ID)
	{
		if (VATaxID_CheckLog_ID < 1) 
			set_Value (COLUMNNAME_VATaxID_CheckLog_ID, null);
		else 
			set_Value (COLUMNNAME_VATaxID_CheckLog_ID, VATaxID_CheckLog_ID);
	}

	@Override
	public int getVATaxID_CheckLog_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_VATaxID_CheckLog_ID);
	}

	@Override
	public void setVATaxIDLastAttemptedAt (final @Nullable java.sql.Timestamp VATaxIDLastAttemptedAt)
	{
		set_Value (COLUMNNAME_VATaxIDLastAttemptedAt, VATaxIDLastAttemptedAt);
	}

	@Override
	public java.sql.Timestamp getVATaxIDLastAttemptedAt() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_VATaxIDLastAttemptedAt);
	}

	/** 
	 * VATaxIDStatus AD_Reference_ID=542125
	 * Reference name: USt-IdNr.-Prüfstatus
	 */
	public static final int VATAXIDSTATUS_AD_Reference_ID=542125;
	/** NotChecked = NotChecked */
	public static final String VATAXIDSTATUS_NotChecked = "NotChecked";
	/** RequestSent = RequestSent */
	public static final String VATAXIDSTATUS_RequestSent = "RequestSent";
	/** Valid = Valid */
	public static final String VATAXIDSTATUS_Valid = "Valid";
	/** Invalid = Invalid */
	public static final String VATAXIDSTATUS_Invalid = "Invalid";
	/** NotSupported = NotSupported */
	public static final String VATAXIDSTATUS_NotSupported = "NotSupported";
	/** ServiceUnavailable = ServiceUnavailable */
	public static final String VATAXIDSTATUS_ServiceUnavailable = "ServiceUnavailable";
	@Override
	public void setVATaxIDStatus (final java.lang.String VATaxIDStatus)
	{
		set_Value (COLUMNNAME_VATaxIDStatus, VATaxIDStatus);
	}

	@Override
	public java.lang.String getVATaxIDStatus() 
	{
		return get_ValueAsString(COLUMNNAME_VATaxIDStatus);
	}

	@Override
	public void setVisitorsAddress (final boolean VisitorsAddress)
	{
		set_Value (COLUMNNAME_VisitorsAddress, VisitorsAddress);
	}

	@Override
	public boolean isVisitorsAddress() 
	{
		return get_ValueAsBoolean(COLUMNNAME_VisitorsAddress);
	}
}