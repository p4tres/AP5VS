package utb.fai.soapservice;

import org.springframework.ws.soap.server.endpoint.annotation.FaultCode;
import org.springframework.ws.soap.server.endpoint.annotation.SoapFault;

/**
 * Chyba (neplatne data, neexistujuci zaznam) - klientovi sa vrati SOAP Fault
 */
@SoapFault(faultCode = FaultCode.CLIENT)
public class LibraryException extends RuntimeException {

    public LibraryException(String message) {
        super(message);
    }
}
