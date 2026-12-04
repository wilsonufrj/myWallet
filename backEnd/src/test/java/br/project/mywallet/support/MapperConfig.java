package br.project.mywallet.support;

import br.project.mywallet.infrastructure.mappers.WalletMapper;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

@Configuration
@ComponentScan(basePackageClasses = WalletMapper.class)
public class MapperConfig {
}
