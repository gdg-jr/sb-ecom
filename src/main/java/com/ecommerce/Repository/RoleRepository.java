package com.ecommerce.Repository;

import com.ecommerce.Model.AppRole;
import com.ecommerce.Model.Role;
import org.springframework.data.jpa.repository.JpaRepository;


import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role,Integer> {
    Optional<Role> findByRoleName(AppRole appRole);
}
