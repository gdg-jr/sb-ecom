package com.ecommerce.Controller;

import com.ecommerce.Model.AppRole;
import com.ecommerce.Model.Role;
import com.ecommerce.Model.User;
import com.ecommerce.Repository.RoleRepository;
import com.ecommerce.Repository.UserRepository;
import com.ecommerce.Security.jwt.*;
import com.ecommerce.Security.services.UserDetailsImpl;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
///This is generic mapping prefix for all API calls in this COntroller
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private AuthenticationManager authenticationManager;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    UserRepository userRepository;
    @Autowired
    PasswordEncoder encoder;
    @Autowired
    RoleRepository roleRepository;

    @PostMapping("/signin")
    public ResponseEntity<?> authenticateUser(@RequestBody LoginRequest loginRequest){
        Authentication authentication;
        try{
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            loginRequest.getUsername(),
                            loginRequest.getPassword()
                    )
            );
        }catch(AuthenticationException e){
            Map<String,Object> map = new HashMap<>();
            map.put("message: ", "Bad Credential");
            map.put("status:", false);

            return new ResponseEntity<Object>(map, HttpStatus.BAD_REQUEST);
        }
        SecurityContextHolder.getContext().setAuthentication(authentication);
        ///The below UserDetailsImpl is in place of default userImplementation that Spring has for authentication
        ///this would have more custom controls and data as we want to use. 'Id' being one of the examples.
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        ResponseCookie jwtCookie = jwtUtils.generateJwtCookie(userDetails);
        List<String> roles = (userDetails).getAuthorities().stream()
                .map(item->item.getAuthority())
                .collect(Collectors.toList());
        UserInfoResponse response = new UserInfoResponse(userDetails.getId(), userDetails.getUsername(), roles);
        ///this is where the cookie is passed in the header
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE,jwtCookie.toString()).body(response);
    }

    @PostMapping("/signup")
    public ResponseEntity<?> registerUser(@Valid @RequestBody SignupRequest signupRequest){
        if (userRepository.existsByUserName(signupRequest.getUsername())){
            return ResponseEntity.badRequest().body(new MessageResonse("Error: Username already exist!"));
        }
        if (userRepository.existsByEmail(signupRequest.getEmail())){
            return ResponseEntity.badRequest().body(new MessageResonse("Error: Email already used!"));
        }

        User user = new User(
                signupRequest.getUsername(),
                signupRequest.getEmail(),
                ///good practice to encode the password before saving in the database
                encoder.encode(signupRequest.getPassword())
        );
        ///String is what user is going to pass from front end
        Set<String> strRoles = signupRequest.getRole();
        ///The same String list above is being converted to Role set that is defined in the code.
        Set<Role> roles= new HashSet<>();

        if (strRoles == null){
            Role userRole = roleRepository.findByRoleName(AppRole.ROLE_USER)
                    .orElseThrow(()-> new RuntimeException(("Error: Role is not found!")));
            roles.add(userRole);
        }else{
            strRoles.forEach(role->{
                switch (role){
                    case "admin":
                        Role adminRole = roleRepository.findByRoleName(AppRole.ROLE_ADMIN)
                                .orElseThrow(()-> new RuntimeException(("Error: Role is not found!")));
                        roles.add(adminRole);
                        break;
                    case "seller":
                        Role sellerRole = roleRepository.findByRoleName(AppRole.ROLE_SELLER)
                                .orElseThrow(()-> new RuntimeException(("Error: Role is not found!")));
                        roles.add(sellerRole);
                        break;
                    default:
                        Role userRole = roleRepository.findByRoleName(AppRole.ROLE_USER)
                                .orElseThrow(()-> new RuntimeException(("Error: Role is not found!")));
                        roles.add(userRole);
                }
            });
        }
        /// after all these are done, the role is added in the user for database.
        user.setRoles(roles);
        /// then all passed in the userRepository together for database
        userRepository.save(user);
        return ResponseEntity.ok(new MessageResonse("User Registered successfully!"));
    }

    @GetMapping("/username")
    public String currentUsername(Authentication authentication){
        if(authentication!=null){
            return authentication.getName();
        }
        else{
            return "no user found in this cookie session :( !";
        }
    }

    @GetMapping("/user")
    public ResponseEntity<?> getUserDetails(Authentication authentication){
        if(authentication!=null) {
            UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();

            List<String> roles = (userDetails).getAuthorities().stream()
                    .map(item -> item.getAuthority())
                    .collect(Collectors.toList());

            UserInfoResponse response = new UserInfoResponse(userDetails.getId(), userDetails.getUsername(), roles);
            return ResponseEntity.ok().body(response);
        }
        else{
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new MessageResonse("no user details found in this cookie session :( !"));
        }
    }

    @PostMapping("/signout")
    public ResponseEntity<?> signout(Authentication authentication){
        String captureuserName = "";
        if (authentication!=null) {
            captureuserName = authentication.getName();

            ResponseCookie jwtCookie = jwtUtils.getCleanJwtCookie();
            return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE,jwtCookie.toString())
                    .body(new MessageResonse(captureuserName +" Successfully signed out successfully!"));
        }
        else {
            ResponseCookie jwtCookie = jwtUtils.getCleanJwtCookie();
            return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, jwtCookie.toString())
                    .body(new MessageResonse("Boooo... There was nobody to signout!! :D"));
        }
    }
}
