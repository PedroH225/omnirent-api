package br.com.omnirent.security.dto;

import java.time.LocalDate;

import br.com.omnirent.user.domain.UserIdentityInput;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterDTO(
		@NotBlank(message = "required")
		@Size(min=5, max = 100, message = "size")
		String name, 
		
		@NotBlank(message = "required")
		@Size(min=3, max = 50, message = "size")	
		String username,
		
		@NotBlank(message = "required")
		@Email(message = "invalid_email")
		@Schema(example = "user@example.com")
		String email,
		
		@NotNull(message = "required")
		@Past(message = "past")
		@Schema(description = "Birth date in YYYY-MM-DD format. It must be earlier than today.", example = "1990-01-01")
		LocalDate birthDate,
		
		@NotBlank(message = "required")
		@Size(min = 8, max = 100, message = "size")
		@Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "password.pattern")
		@Schema(example = "ExamplePassword42")
		String password,
		
		@NotBlank(message = "required")
		@Schema(description = "Password confirmation. It must match password exactly.", example = "ExamplePassword42")
		String repeatedPassword
		
		) implements UserIdentityInput {

	@Override
	public String getUsername() {
		return username;
	}

	@Override
	public String getEmail() {
		return email;
	}}
