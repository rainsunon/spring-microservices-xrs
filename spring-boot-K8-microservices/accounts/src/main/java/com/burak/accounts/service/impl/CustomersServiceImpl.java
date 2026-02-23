package com.xrs.accounts.service.impl;

import com.xrs.accounts.dto.AccountsDto;
import com.xrs.accounts.dto.CardsDto;
import com.xrs.accounts.dto.CustomerDetailsDto;
import com.xrs.accounts.dto.LoansDto;
import com.xrs.accounts.entity.Accounts;
import com.xrs.accounts.entity.Customer;
import com.xrs.accounts.exception.ResourceNotFoundException;
import com.xrs.accounts.mapper.AccountsMapper;
import com.xrs.accounts.mapper.CustomerMapper;
import com.xrs.accounts.repository.AccountsRepository;
import com.xrs.accounts.repository.CustomerRepository;
import com.xrs.accounts.service.ICustomersService;
import com.xrs.accounts.service.client.CardsFeignClient;
import com.xrs.accounts.service.client.LoansFeignClient;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class CustomersServiceImpl implements ICustomersService {

  private AccountsRepository accountsRepository;
  private CustomerRepository customerRepository;
  private CardsFeignClient cardsFeignClient;
  private LoansFeignClient loansFeignClient;

  /**
   * @param mobileNumber - Input Mobile Number
   * @return Customer Details based on a given mobileNumber
   */
  @Override
  public CustomerDetailsDto fetchCustomerDetails(String mobileNumber,String correlationId) {
    Customer customer = customerRepository.findByMobileNumber(mobileNumber).orElseThrow(
      () -> new ResourceNotFoundException("Customer", "mobileNumber", mobileNumber)
    );
    Accounts accounts = accountsRepository.findByCustomerId(customer.getCustomerId()).orElseThrow(
      () -> new ResourceNotFoundException("Account", "customerId", customer.getCustomerId().toString())
    );

    CustomerDetailsDto customerDetailsDto = CustomerMapper.mapToCustomerDetailsDto(customer, new CustomerDetailsDto());
    customerDetailsDto.setAccountsDto(AccountsMapper.mapToAccountsDto(accounts, new AccountsDto()));

    ResponseEntity<LoansDto> loansDtoResponseEntity = loansFeignClient.fetchLoanDetails(correlationId,mobileNumber);
    if(null!=loansDtoResponseEntity){
      customerDetailsDto.setLoansDto(loansDtoResponseEntity.getBody());
    }

    ResponseEntity<CardsDto> cardsDtoResponseEntity = cardsFeignClient.fetchCardDetails(correlationId,mobileNumber);
    if(null!=cardsDtoResponseEntity){
      customerDetailsDto.setCardsDto(cardsDtoResponseEntity.getBody());
    }

    return customerDetailsDto;

  }
}
