package online.trilha.api.infra.armazenamento;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * O R2 da Cloudflare, pela API do S3. As chaves vêm das variáveis de ambiente
 * (R2_ACCOUNT_ID, R2_ACCESS_KEY_ID, R2_SECRET_ACCESS_KEY, R2_BUCKET), nunca do
 * repositório. O cliente só é montado no primeiro uso: sem as chaves, a API
 * sobe normalmente e só o arquivo responde 503.
 */
@Component
public class R2Armazenamento implements Armazenamento {

    private static final Logger LOG = LoggerFactory.getLogger(R2Armazenamento.class);

    private final String conta, chave, segredo, bucket;
    private volatile S3Client cliente;
    private volatile S3Presigner assinador;

    public R2Armazenamento(@Value("${api.armazenamento.r2.conta:}") String conta,
                           @Value("${api.armazenamento.r2.chave:}") String chave,
                           @Value("${api.armazenamento.r2.segredo:}") String segredo,
                           @Value("${api.armazenamento.r2.bucket:}") String bucket) {
        this.conta = conta;
        this.chave = chave;
        this.segredo = segredo;
        this.bucket = bucket;
    }

    @Override
    public void guardar(String caminho, byte[] conteudo, String tipoMime) {
        try {
            cliente().putObject(PutObjectRequest.builder().bucket(bucket).key(caminho).contentType(tipoMime).build(),
                    RequestBody.fromBytes(conteudo));
        } catch (ArmazenamentoIndisponivelException e) {
            throw e;
        } catch (RuntimeException e) {
            LOG.error("R2 recusou o envio de {}", caminho, e);
            throw new ArmazenamentoIndisponivelException("Não consegui guardar o arquivo agora. Tente de novo.", e);
        }
    }

    @Override
    public String link(String caminho, Duration validade, String nomeParaBaixar) {
        cliente();
        GetObjectRequest.Builder pedido = GetObjectRequest.builder().bucket(bucket).key(caminho);
        if (nomeParaBaixar != null) {
            pedido.responseContentDisposition("attachment; filename*=UTF-8''"
                    + URLEncoder.encode(nomeParaBaixar, StandardCharsets.UTF_8).replace("+", "%20"));
        }
        return assinador.presignGetObject(GetObjectPresignRequest.builder()
                .signatureDuration(validade).getObjectRequest(pedido.build()).build()).url().toString();
    }

    @Override
    public void apagar(String caminho) {
        cliente().deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(caminho).build());
    }

    private S3Client cliente() {
        if (cliente == null) {
            synchronized (this) {
                if (cliente == null) {
                    if (conta.isBlank() || chave.isBlank() || segredo.isBlank() || bucket.isBlank()) {
                        throw new ArmazenamentoIndisponivelException(
                                "O armazenamento de arquivos não está configurado.", null);
                    }
                    URI endereco = URI.create("https://" + conta + ".r2.cloudflarestorage.com");
                    var credenciais = StaticCredentialsProvider.create(AwsBasicCredentials.create(chave, segredo));
                    assinador = S3Presigner.builder().endpointOverride(endereco).region(Region.of("auto"))
                            .credentialsProvider(credenciais).build();
                    cliente = S3Client.builder().endpointOverride(endereco).region(Region.of("auto"))
                            .credentialsProvider(credenciais).build();
                }
            }
        }
        return cliente;
    }
}
