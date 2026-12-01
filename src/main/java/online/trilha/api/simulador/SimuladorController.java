package online.trilha.api.simulador;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** O simulador público: sem login, só leitura (liberado no SecurityConfig). */
@RestController
@RequestMapping("/api/v1/simulador/empreendimentos")
public class SimuladorController {

    private final SimuladorService simulador;

    public SimuladorController(SimuladorService simulador) {
        this.simulador = simulador;
    }

    @GetMapping
    public List<SimuladorDto.Empreendimento> empreendimentos() {
        return simulador.empreendimentos();
    }

    @GetMapping("/{id}/unidades")
    public List<SimuladorDto.Unidade> unidades(@PathVariable UUID id) {
        return simulador.unidades(id);
    }

    @GetMapping("/{id}/unidades/{imovelId}")
    public SimuladorDto.Simulacao simular(@PathVariable UUID id, @PathVariable UUID imovelId) {
        return simulador.simular(id, imovelId);
    }
}
