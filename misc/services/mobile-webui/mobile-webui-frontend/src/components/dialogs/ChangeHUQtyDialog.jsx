import React, { useState } from 'react';
import PropTypes from 'prop-types';

import { trl } from '../../utils/translations';

import QtyInputField from '../QtyInputField';
import { qtyInfos } from '../../utils/qtyInfos';
import DateInput from '../DateInput';
import DialogButton from './DialogButton';
import Dialog from './Dialog';
import * as uiTrace from '../../utils/ui_trace';

const ChangeHUQtyDialog = ({
  currentQty,
  uom,
  isShowBestBeforeDate = false,
  bestBeforeDate: bestBeforeDateParam,
  isShowLotNo = false,
  lotNo: lotNoParam,
  //
  onSubmit,
  onCloseDialog,
}) => {
  const [qtyInfo, setQtyInfo] = useState(qtyInfos.invalidOfNumber(currentQty));
  const [bestBeforeDate, setBestBeforeDate] = useState(bestBeforeDateParam);
  const [isBestBeforeDateValid, setIsBestBeforeDateValid] = useState(true);
  const [lotNo, setLotNo] = useState(lotNoParam);
  const [qtyChangeDescription, setQtyChangeDescription] = useState('');
  const [isSubmitted, setSubmitted] = useState(false); // not reset: the dialog is closed when the request is done

  const allValid = qtyInfo !== null && qtyInfo.isQtyValid && isBestBeforeDateValid;

  const validateQtyEntered = (qtyEntered) => {
    // Qty shall be positive
    if (qtyEntered <= 0) {
      return trl('activities.picking.notPositiveQtyNotAllowed');
    }

    // OK
    return null;
  };
  const onQtyEntered = (qtyInfo) => {
    setQtyInfo(qtyInfo);
  };
  const onBestBeforeDateEntered = ({ date, isValid }) => {
    setBestBeforeDate(date);
    setIsBestBeforeDateValid(isValid);
  };
  const onLotNoEntered = (e) => {
    const lotNoNew = e.target.value ? e.target.value : '';
    //console.log('onLotNoEntered', { lotNoNew, e });
    setLotNo(lotNoNew);
  };
  const onDescriptionChange = (e) => {
    const description = e.target.value ? e.target.value : '';
    setQtyChangeDescription(description);
  };
  const onDialogYes = () => {
    if (allValid && !isSubmitted) {
      setSubmitted(true);
      const submitRequest = {
        qty: {
          qty: qtyInfos.toNumberOrString(qtyInfo),
          uomCode: uom,
        },
        setBestBeforeDate: isShowBestBeforeDate,
        bestBeforeDate,
        setLotNo: isShowLotNo,
        lotNo,
        description: qtyChangeDescription,
      };
      uiTrace.putContext(submitRequest);
      onSubmit(submitRequest);
    }
  };

  return (
    <div>
      <Dialog className="change-hu-qty-dialog" testId="ChangeHUQtyDialog">
        <div className="table-container">
          <table className="table">
            <tbody>
              <tr>
                <th>{trl('huManager.action.changeQty.qtyLabel')}</th>
                <td>
                  <QtyInputField
                    testId="qtyEntered"
                    qty={qtyInfos.toNumberOrString(qtyInfo)}
                    uom={uom}
                    validateQtyEntered={validateQtyEntered}
                    onQtyChange={onQtyEntered}
                    isRequestFocus={true}
                  />
                </td>
              </tr>
              {isShowBestBeforeDate && (
                <tr>
                  <th>{trl('general.BestBeforeDate')}</th>
                  <td>
                    <div className="field">
                      <div className="control">
                        <DateInput
                          testId="bestBeforeDate"
                          type="date"
                          value={bestBeforeDate}
                          onChange={onBestBeforeDateEntered}
                        />
                      </div>
                    </div>
                  </td>
                </tr>
              )}
              {isShowLotNo && (
                <tr>
                  <th>{trl('general.LotNo')}</th>
                  <td>
                    <div className="field">
                      <div className="control">
                        <input
                          data-testid="lotNo"
                          className="input"
                          type="text"
                          value={lotNo}
                          onChange={onLotNoEntered}
                        />
                      </div>
                    </div>
                  </td>
                </tr>
              )}
              <tr>
                <th>{trl('huManager.action.changeQty.descriptionLabel')}</th>
                <td>
                  <textarea
                    data-testid="description"
                    className="input"
                    value={qtyChangeDescription}
                    onChange={onDescriptionChange}
                  />
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div className="buttons is-centered">
          <DialogButton
            testId="ok-button"
            captionKey="activities.picking.confirmDone"
            className="is-danger"
            disabled={!allValid || isSubmitted}
            onClick={onDialogYes}
          />
          <DialogButton
            testId="cancel-button"
            captionKey="general.cancelText"
            className="is-success"
            onClick={onCloseDialog}
          />
        </div>
      </Dialog>
    </div>
  );
};

ChangeHUQtyDialog.propTypes = {
  // Properties
  currentQty: PropTypes.number.isRequired,
  uom: PropTypes.string.isRequired,
  isShowBestBeforeDate: PropTypes.bool,
  bestBeforeDate: PropTypes.string,
  isShowLotNo: PropTypes.bool,
  lotNo: PropTypes.string,

  // Callbacks
  onCloseDialog: PropTypes.func,
  onSubmit: PropTypes.func.isRequired,
};

export default ChangeHUQtyDialog;
