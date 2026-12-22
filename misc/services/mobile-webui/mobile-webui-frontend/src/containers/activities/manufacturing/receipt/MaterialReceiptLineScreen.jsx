import React, { useEffect, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { trl } from '../../../../utils/translations';

import { toastError } from '../../../../utils/toast';
import {
  postManufacturingReceiveEventThunk,
  updateManufacturingLUReceiptTarget,
} from '../../../../actions/ManufacturingActions';
import { updateHeaderEntry } from '../../../../actions/HeaderActions';
import {
  manufacturingReceiptNewHUScreen,
  manufacturingReceiptReceiveTargetScreen,
} from '../../../../routes/manufacturing_receipt';
import {
  getActivityByIdFromWFProcess,
  getCustomQRCodeFormats,
  getLineByIdFromActivity,
  getWfProcess,
} from '../../../../reducers/wfProcesses';

import PickQuantityButton from './PickQuantityButton';
import { subtractQtys } from '../../../../utils/qtys';
import { toQRCodeDisplayable } from '../../../../utils/qrCode/hu';
import ButtonWithIndicator from '../../../../components/buttons/ButtonWithIndicator';
import Spinner from '../../../../components/Spinner';
import { useScreenDefinition } from '../../../../hooks/useScreenDefinition';
import { getWFProcessScreenLocation } from '../../../../routes/workflow_locations';
import { APPLICATION_ID_Picking } from '../../../../apps/picking';
import { attributesMapToArray } from '../../../../reducers/wfProcesses/manufacturing_receipt';
import { getReadOnlyAttributesFromActivity } from '../../../../reducers/wfProcesses/picking/getReadAttributesFromActivity';

const MaterialReceiptLineScreen = () => {
  const { history, url, applicationId, wfProcessId, activityId, lineId } = useScreenDefinition({
    screenId: 'MaterialReceiptLineScreen',
    back: getWFProcessScreenLocation,
  });

  const {
    activityCaption,
    userInstructions,
    lineProps: {
      aggregateToLU,
      aggregateToTU,
      currentReceivingHU,
      availableReceivingTargets,
      availableReceivingTUTargets,
      productName,
      uom,
      catchWeightUomSymbol,
      qtyReceived,
      qtyToReceive,
      skipReceiveTargetStep,
      editableAttributes,
      catchWeightScanRequired,
      receiveOnePiecePerScan,
      defaultLotNo,
      defaultBestBeforeDate,
    },
    pickTo,
    customQRCodeFormats,
    readOnlyAttributes,
  } = useSelector((state) => getPropsFromState({ state, wfProcessId, activityId, lineId }));
  const [showSpinner, setShowSpinner] = useState(false);

  const dispatch = useDispatch();
  useEffect(() => {
    dispatch(
      updateHeaderEntry({
        location: url,
        caption: activityCaption,
        userInstructions,
        values: [
          {
            caption: trl('activities.mfg.ProductName'),
            value: productName,
            bold: true,
          },
          {
            caption: trl('activities.mfg.receipts.qtyToReceiveTarget'),
            value: `${qtyToReceive} ${uom}`,
            bold: true,
          },
          {
            caption: trl('activities.mfg.receipts.qtyReceived'),
            value: `${qtyReceived} ${uom}`,
            bold: true,
          },
          {
            caption: trl('activities.mfg.receipts.qtyToReceive'),
            value: `${Math.max(subtractQtys(qtyToReceive, qtyReceived), 0)} ${uom}`,
            bold: true,
          },
        ],
      })
    );
  }, []);

  const handleQuantityChange = ({
    qtyEnteredAndValidated,
    catchWeight,
    catchWeightUom,
    bestBeforeDate,
    productionDate,
    lotNo,
    attributeValues, // { [attributeCode]: value } map from EditableAttributesSection, via GetQuantityDialog
    barcode, // i.e. the catch weight QR code
    isDone = true,
  }) => {
    // shall not happen
    if (!aggregateToLU && !currentReceivingHU && !aggregateToTU) {
      console.log('skip receiving qty because there is no target');
      return;
    }

    setShowSpinner(true);
    dispatch(
      postManufacturingReceiveEventThunk({
        wfProcessId,
        activityId,
        lineId,
        qtyReceived: Number(qtyEnteredAndValidated),
        pickTo,
        catchWeight,
        catchWeightUom,
        bestBeforeDate,
        productionDate,
        lotNo,
        attributes: attributesMapToArray(attributeValues),
        barcode,
      })
    )
      .then(() => {
        if (isDone) {
          history.goBack();
        }
      })
      .catch((axiosError) => toastError({ axiosError }))
      .finally(() => setShowSpinner(false));
  };

  const handleClick = () => {
    // Skipping the chooser can leave nothing to choose at all: a single pallet and no TU on offer.
    // Then the target is selected right away and the operator stays on the line, ready for the quantity.
    // No separate "LU receiving is allowed" check is needed - switching LU receiving off empties this list.
    const luTargets = availableReceivingTargets?.values ?? [];
    const tuTargets = availableReceivingTUTargets?.values ?? [];
    if (skipReceiveTargetStep && luTargets.length === 1 && tuTargets.length === 0) {
      dispatch(updateManufacturingLUReceiptTarget({ wfProcessId, activityId, lineId, target: luTargets[0] }));
      return;
    }

    // When the profile skips the receive-target step, go straight to the Packvorschrift (new HU) list,
    // bypassing the new-Gebinde-vs-scan-existing chooser.
    const targetLocation = skipReceiveTargetStep
      ? manufacturingReceiptNewHUScreen({ applicationId, wfProcessId, activityId, lineId })
      : manufacturingReceiptReceiveTargetScreen({ applicationId, wfProcessId, activityId, lineId });
    history.push(targetLocation);
  };

  let allowReceivingQty = false;
  let btnReceiveTargetCaption = trl('activities.mfg.receipts.btnReceiveTarget');
  let btnReceiveTargetCaption2 = '';
  if (aggregateToLU) {
    if (aggregateToLU.newLU) {
      btnReceiveTargetCaption = aggregateToLU.newLU.luCaption;
      btnReceiveTargetCaption2 = aggregateToLU.newLU.tuCaption;
      allowReceivingQty = true;
    } else if (aggregateToLU.existingLU) {
      btnReceiveTargetCaption = toQRCodeDisplayable(aggregateToLU.existingLU.huQRCode);
      allowReceivingQty = true;
    } else {
      console.warn('Unhandled aggregateToLU', aggregateToLU);
      allowReceivingQty = false;
    }
  } else if (aggregateToTU?.newTU) {
    btnReceiveTargetCaption = aggregateToTU.newTU?.caption;
    allowReceivingQty = true;
  } else if (currentReceivingHU) {
    btnReceiveTargetCaption = toQRCodeDisplayable(currentReceivingHU.huQRCode);
    allowReceivingQty = true;
  }

  // When the quantity action stays disabled because no receiving Gebinde can be resolved,
  // surface the backend's localized reason as a hint (instead of a silently-disabled button).
  // Safe to key off emptyReason: the backend sets it ONLY when the target lists are empty
  // (MaterialReceiptActivityHandler.getNewTU/LUTargets) — it is never present alongside targets.
  const noGebindeReason = !allowReceivingQty
    ? availableReceivingTargets?.emptyReason || availableReceivingTUTargets?.emptyReason
    : null;

  return (
    <>
      {showSpinner && <Spinner />}
      <div className="section pt-2">
        <ButtonWithIndicator caption={btnReceiveTargetCaption} onClick={handleClick} testId="receive-target-button">
          <div className="row is-full is-size-7">{btnReceiveTargetCaption2}</div>
        </ButtonWithIndicator>
        <PickQuantityButton
          qtyTarget={subtractQtys(qtyToReceive, qtyReceived)}
          catchWeightUom={catchWeightUomSymbol}
          isDisabled={!allowReceivingQty}
          onClick={handleQuantityChange}
          uom={uom}
          caption={trl('activities.mfg.receipts.btnReceiveProducts')}
          customQRCodeFormats={customQRCodeFormats}
          editableAttributes={editableAttributes}
          readOnlyAttributes={readOnlyAttributes}
          defaultLotNo={defaultLotNo}
          defaultBestBeforeDate={defaultBestBeforeDate}
          // the backend's effective flag: setting on, main finished good, catch-weight product (weight captured at receipt or not)
          isCatchWeightScanMandatory={!!catchWeightScanRequired}
          isOnePiecePerScan={!!receiveOnePiecePerScan}
        />
        {noGebindeReason && (
          <p className="help is-danger" data-testid="receive-no-gebinde-hint">
            {noGebindeReason}
          </p>
        )}
      </div>
    </>
  );
};

const getPropsFromState = ({ state, wfProcessId, activityId, lineId }) => {
  const wfProcess = getWfProcess(state, wfProcessId);
  const activity = getActivityByIdFromWFProcess(wfProcess, activityId);
  const lineProps = getLineByIdFromActivity(activity, lineId);
  const customQRCodeFormats = getCustomQRCodeFormats({ activity });
  // console.log('getPropsFromState', { customQRCodeFormats, activity });

  return {
    activityCaption: activity.caption,
    userInstructions: activity.userInstructions,
    lineProps,
    pickTo: getPickTo({ wfProcess }),
    customQRCodeFormats,
    readOnlyAttributes: getReadOnlyAttributesFromActivity({ activity }),
  };
};

const getPickTo = ({ wfProcess }) => {
  const parent = wfProcess?.parent;
  if (!parent) {
    return;
  }
  if (parent.applicationId !== APPLICATION_ID_Picking) {
    return null;
  }

  return {
    wfProcessId: parent.wfProcessId,
    activityId: parent.activityId,
    lineId: parent.lineId,
  };
};

export default MaterialReceiptLineScreen;
