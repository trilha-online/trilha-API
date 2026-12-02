package online.trilha.api.infra.validacao;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/** Telefone inválido (com DDD). Vazio ou nulo passa: quem exige o campo é o @NotBlank. */
@Documented
@Constraint(validatedBy = Telefone.Validador.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface Telefone {

    String message() default "Telefone inválido (com DDD)";

    /** Aceita o DDI 55 na frente (as fichas do painel aceitam: telefoneNacional). */
    boolean aceitaDdi() default false;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<Telefone, String> {
        private boolean aceitaDdi;

        @Override
        public void initialize(Telefone anotacao) {
            this.aceitaDdi = anotacao.aceitaDdi();
        }

        @Override
        public boolean isValid(String valor, ConstraintValidatorContext contexto) {
            if (valor == null || valor.isBlank()) return true;
            return Documentos.telefoneValido(aceitaDdi ? Documentos.telefoneNacional(valor) : valor);
        }
    }
}
