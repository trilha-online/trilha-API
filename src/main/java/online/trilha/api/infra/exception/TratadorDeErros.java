package online.trilha.api.infra.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class TratadorDeErros {

    private static final Logger log = LoggerFactory.getLogger(TratadorDeErros.class);

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    public ResponseEntity<ErroDto> naoEncontrado(RecursoNaoEncontradoException e, HttpServletRequest req) {
        return resposta(HttpStatus.NOT_FOUND, e.getMessage(), req);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErroDto> rotaInexistente(NoResourceFoundException e, HttpServletRequest req) {
        return resposta(HttpStatus.NOT_FOUND, "Rota não encontrada.", req);
    }

    @ExceptionHandler(CredenciaisInvalidasException.class)
    public ResponseEntity<ErroDto> credenciaisInvalidas(CredenciaisInvalidasException e, HttpServletRequest req) {
        return resposta(HttpStatus.UNAUTHORIZED, e.getMessage(), req);
    }

    @ExceptionHandler(RegraDeNegocioException.class)
    public ResponseEntity<ErroDto> regraDeNegocio(RegraDeNegocioException e, HttpServletRequest req) {
        return resposta(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage(), req);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErroDto> validacao(MethodArgumentNotValidException e, HttpServletRequest req) {
        var campos = e.getFieldErrors().stream().map(ErroDto.CampoInvalidoDto::new).toList();
        return ResponseEntity.badRequest()
                .body(ErroDto.deValidacao("Há campos inválidos.", req, campos));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErroDto> corpoIlegivel(HttpMessageNotReadableException e, HttpServletRequest req) {
        return resposta(HttpStatus.BAD_REQUEST, "O corpo da requisição está mal formado.", req);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErroDto> metodoNaoPermitido(HttpRequestMethodNotSupportedException e, HttpServletRequest req) {
        return resposta(HttpStatus.METHOD_NOT_ALLOWED, "Método " + e.getMethod() + " não aceito nesta rota.", req);
    }

    /**
     * O banco recusou por integridade (chave estrangeira, único). Os services
     * conferem antes e dão a mensagem certa; isto cobre a corrida entre a
     * conferência e a gravação, sem vazar o nome da constraint.
     */
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ErroDto> conflito(RuntimeException e, HttpServletRequest req) {
        return resposta(HttpStatus.CONFLICT,
                "O banco recusou a gravação: há registros ligados a este, ou um dado repetido.", req);
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ErroDto> arquivoGrande(RuntimeException e, HttpServletRequest req) {
        return resposta(HttpStatus.CONTENT_TOO_LARGE, "Arquivo muito grande. O limite é 15 MB.", req);
    }

    @ExceptionHandler(online.trilha.api.infra.armazenamento.ArmazenamentoIndisponivelException.class)
    public ResponseEntity<ErroDto> armazenamento(online.trilha.api.infra.armazenamento.ArmazenamentoIndisponivelException e,
                                                 HttpServletRequest req) {
        return resposta(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), req);
    }

    @ExceptionHandler(online.trilha.api.infra.asaas.AsaasException.class)
    public ResponseEntity<ErroDto> asaas(online.trilha.api.infra.asaas.AsaasException e, HttpServletRequest req) {
        return resposta(HttpStatus.BAD_GATEWAY, e.getMessage(), req);
    }

    @ExceptionHandler(SemPermissaoException.class)
    public ResponseEntity<ErroDto> semPermissaoParaIsto(SemPermissaoException e, HttpServletRequest req) {
        return resposta(HttpStatus.FORBIDDEN, e.getMessage(), req);
    }

    @ExceptionHandler({AccessDeniedException.class, AuthorizationDeniedException.class})
    public ResponseEntity<ErroDto> semPermissao(RuntimeException e, HttpServletRequest req) {
        return resposta(HttpStatus.FORBIDDEN, "Você não tem permissão para isso.", req);
    }

    /**
     * Qualquer erro não previsto. O detalhe vai para o log do servidor, nunca para
     * a resposta: mensagem de exceção pode carregar SQL, nome de tabela ou dado de cliente.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErroDto> inesperado(Exception e, HttpServletRequest req) {
        log.error("Erro inesperado em {} {}", req.getMethod(), req.getRequestURI(), e);
        return resposta(HttpStatus.INTERNAL_SERVER_ERROR,
                "Erro interno. O registro do problema ficou no servidor.", req);
    }

    private ResponseEntity<ErroDto> resposta(HttpStatus status, String mensagem, HttpServletRequest req) {
        return ResponseEntity.status(status).body(ErroDto.de(status, mensagem, req));
    }
}
