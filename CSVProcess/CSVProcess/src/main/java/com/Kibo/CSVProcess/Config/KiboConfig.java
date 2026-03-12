package com.Kibo.CSVProcess.Config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;


import com.kibocommerce.sdk.common.ApiCredentials;
import com.kibocommerce.sdk.common.KiboConfiguration;

@Configuration
public class KiboConfig {

	
	    @Bean
		public KiboConfiguration getConfiguration() {
			KiboConfiguration config =  KiboConfiguration.builder()
					.withTenantId(53000)
					.withSiteId(77921)
					.withCredentials(
							ApiCredentials.builder().setClientId("sakshi")
							.setClientSecret("be89feafb83c4bec8df442904982798e").build())
					.withTenantHost("t53000.sandbox.mozu.com")
					.withHomeHost("home.mozu.com")
					.build();
					
			
			  config.getClient().setReadTimeout(120000);
			    config.getClient().setConnectTimeout(60000);
			    
		  	return config;
					
		}
	    
	}