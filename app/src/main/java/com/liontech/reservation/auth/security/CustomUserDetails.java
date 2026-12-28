/*
작성자: 최용건
작성일: 2026-12-07
설명: Spring Security 사용자 및 권한 정보 제공
2026-12-10 수정: 인증 식별자와 계정 상태 설명 보완
*/
package com.liontech.reservation.auth.security;

import java.util.Collection;
import java.util.List;

import com.liontech.reservation.domain.user.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

// 사용자 엔티티의 Spring Security 인증 principal 변환.
public class CustomUserDetails implements UserDetails {

	private final User user;

	public CustomUserDetails(User user) {
		this.user = user;
	}

	public User getUser() {
		return user;
	}

	// Security 역할 접두사를 포함한 사용자 권한 변환.
	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
	}

	@Override
	public String getPassword() {
		return user.getPassword();
	}

	// 이메일을 Spring Security의 사용자 식별자로 사용.
	@Override
	public String getUsername() {
		return user.getEmail();
	}

	// 계정 및 자격 증명의 만료, 잠금, 활성화 제한 없음.
	@Override
	public boolean isAccountNonExpired() {
		return true;
	}

	@Override
	public boolean isAccountNonLocked() {
		return true;
	}

	@Override
	public boolean isCredentialsNonExpired() {
		return true;
	}

	@Override
	public boolean isEnabled() {
		return true;
	}
}
