package org.budget.budgetbackend.controller;

import org.budget.budgetbackend.dto.LoginRequest;
import org.budget.budgetbackend.dto.LoginResponse;
import org.budget.budgetbackend.exception.UserNotFoundException;
import org.budget.budgetbackend.model.User;
import org.budget.budgetbackend.service.UserService;
import org.budget.budgetbackend.exception.InvalidCredentialsException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    public ResponseEntity<User> register(@RequestBody User user) {
        User createdUser = userService.registerUser(user.getEmail(), user.getPassword(), user.getFullName(), user.getPhoneNumber());
        return new ResponseEntity<>(createdUser, HttpStatus.CREATED);
    }

    /*@PostMapping("/login")
    public ResponseEntity<User> login(@RequestBody LoginRequest loginRequest) {
        return userService.loginUser(loginRequest.getEmail(), loginRequest.getPassword())
                .map(user -> new ResponseEntity<>(user, HttpStatus.OK))
                .orElseThrow(() -> new InvalidCredentialsException("Invalid credentials"));
    }*/

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest loginRequest) {
        return userService.loginUser(loginRequest.getEmail(), loginRequest.getPassword())
                .map(user -> {
                    LoginResponse response = new LoginResponse();
                    response.setSessionToken(user.getSessionToken());
                    response.setFullName(user.getFullName());
                    return new ResponseEntity<>(response, HttpStatus.OK);
                })
                .orElseThrow(() -> new InvalidCredentialsException("Invalid credentials"));
    }


    @GetMapping("/profile")
    public ResponseEntity<User> getProfile(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorizationHeader) {
        String token = authorizationHeader.replace("Bearer ", "");
        User user = userService.findBySessionToken(token)
                .orElseThrow(() -> new UserNotFoundException("User not found or token expired"));
        return new ResponseEntity<>(user, HttpStatus.OK);
    }

    @PutMapping("/update")
    public ResponseEntity<User> updateProfile(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorizationHeader,
            @RequestBody User updatedUser) {

        String token = authorizationHeader.replace("Bearer ", "");
        User existingUser = userService.findBySessionToken(token)
                .orElseThrow(() -> new UserNotFoundException("User not found or token expired"));

        existingUser.setFullName(updatedUser.getFullName());
        existingUser.setPhoneNumber(updatedUser.getPhoneNumber());

        if (updatedUser.getEmail() != null && !updatedUser.getEmail().isEmpty()) {
            existingUser.setEmail(updatedUser.getEmail());
        }

        if (updatedUser.getPassword() != null && !updatedUser.getPassword().isEmpty()) {
            existingUser.setPassword(updatedUser.getPassword());
        }

        User updatedUserResponse = userService.updateUser(existingUser, updatedUser);
        return new ResponseEntity<>(existingUser, HttpStatus.OK);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorizationHeader) {
        String token = authorizationHeader.replace("Bearer ", "");
        userService.logoutUser(token); // Implement this method in UserService
        return new ResponseEntity<>(HttpStatus.OK);
    }



}

